package com.prepforge.service;

import com.prepforge.dto.CreateSolutionRequest;
import com.prepforge.dto.ProblemResponse;
import com.prepforge.dto.SolutionResponse;
import com.prepforge.dto.SyncProblemRequest;
import com.prepforge.dto.SyncProblemResponse;
import com.prepforge.entity.Problem;
import com.prepforge.entity.ProblemStatus;
import com.prepforge.entity.Solution;
import com.prepforge.entity.SyncIdempotencyKey;
import com.prepforge.entity.User;
import com.prepforge.exception.BadRequestException;
import com.prepforge.exception.DuplicateResourceException;
import com.prepforge.exception.InvalidCredentialsException;
import com.prepforge.repository.ProblemRepository;
import com.prepforge.repository.SolutionRepository;
import com.prepforge.repository.SyncIdempotencyKeyRepository;
import com.prepforge.repository.UserRepository;
import com.prepforge.security.TokenHashing;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Handles idempotent Chrome extension problem + optional solution sync with upsert semantics.
 */
@Service
public class SyncService {

    private static final int MAX_KEY_LENGTH = 128;
    private static final Comparator<String> TOPIC_ORDER =
            String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder());

    private final UserRepository userRepository;
    private final ProblemRepository problemRepository;
    private final SolutionRepository solutionRepository;
    private final SyncIdempotencyKeyRepository idempotencyKeyRepository;
    private final ObjectMapper objectMapper;

    public SyncService(
            UserRepository userRepository,
            ProblemRepository problemRepository,
            SolutionRepository solutionRepository,
            SyncIdempotencyKeyRepository idempotencyKeyRepository,
            ObjectMapper objectMapper
    ) {
        this.userRepository = userRepository;
        this.problemRepository = problemRepository;
        this.solutionRepository = solutionRepository;
        this.idempotencyKeyRepository = idempotencyKeyRepository;
        this.objectMapper = objectMapper;
    }

    public record SyncOutcome(int status, String bodyJson, boolean replayed) {
    }

    @Transactional
    public SyncOutcome syncProblem(String userEmail, String rawIdempotencyKey, SyncProblemRequest request) {
        String idempotencyKey = validateIdempotencyKey(rawIdempotencyKey);
        User user = resolveUser(userEmail);
        String requestHash = computeCanonicalHash(request);

        Optional<SyncIdempotencyKey> existingKey =
                idempotencyKeyRepository.findByUserIdAndIdempotencyKey(user.getId(), idempotencyKey);
        if (existingKey.isPresent()) {
            SyncIdempotencyKey record = existingKey.get();
            if (!record.getRequestHash().equals(requestHash)) {
                throw new DuplicateResourceException("Idempotency-Key was already used with a different payload");
            }
            return new SyncOutcome(record.getResponseStatus(), record.getResponseBody(), true);
        }

        // Upsert Problem by (user_id, leetcode_number) when non-null; otherwise create new
        Problem problem;
        String problemAction;
        if (request.leetcodeNumber() != null) {
            Optional<Problem> existingProblem =
                    problemRepository.findByUserIdAndLeetcodeNumber(user.getId(), request.leetcodeNumber());
            if (existingProblem.isPresent()) {
                problem = existingProblem.get();
                problem.setTitle(request.title());
                problem.setUrl(request.url());
                problem.setDifficulty(request.difficulty());
                if (request.status() != null) {
                    problem.applyStatus(request.status());
                }
                problem.replaceTopics(toTopicSet(request.topics()));
                problem.setNotes(request.notes());
                problem = problemRepository.saveAndFlush(problem);
                problemAction = "UPDATED";
            } else {
                problem = problemRepository.saveAndFlush(new Problem(
                        user,
                        request.leetcodeNumber(),
                        request.title(),
                        request.url(),
                        request.difficulty(),
                        request.status() != null ? request.status() : ProblemStatus.UNSOLVED,
                        toTopicSet(request.topics()),
                        request.notes()
                ));
                problemAction = "CREATED";
            }
        } else {
            problem = problemRepository.saveAndFlush(new Problem(
                    user,
                    null,
                    request.title(),
                    request.url(),
                    request.difficulty(),
                    request.status() != null ? request.status() : ProblemStatus.UNSOLVED,
                    toTopicSet(request.topics()),
                    request.notes()
            ));
            problemAction = "CREATED";
        }

        // Upsert optional Solution by (problem_id, title, language)
        SolutionResponse solutionResponse = null;
        String solutionAction = "NONE";
        if (request.solution() != null) {
            CreateSolutionRequest solReq = request.solution();
            Optional<Solution> existingSol = solutionRepository
                    .findByProblemIdAndTitleIgnoreCaseAndLanguageIgnoreCase(
                            problem.getId(), solReq.title(), solReq.language()
                    );
            Solution solution;
            if (existingSol.isPresent()) {
                solution = existingSol.get();
                solution.setTitle(solReq.title());
                solution.setLanguage(solReq.language());
                solution.setCode(solReq.code());
                solution.setExplanation(solReq.explanation());
                solution.setTimeComplexity(solReq.timeComplexity());
                solution.setSpaceComplexity(solReq.spaceComplexity());
                solution = solutionRepository.saveAndFlush(solution);
                solutionAction = "UPDATED";
            } else {
                solution = solutionRepository.saveAndFlush(new Solution(
                        problem,
                        solReq.title(),
                        solReq.language(),
                        solReq.code(),
                        solReq.explanation(),
                        solReq.timeComplexity(),
                        solReq.spaceComplexity()
                ));
                solutionAction = "CREATED";
            }
            solutionResponse = toSolutionResponse(solution);
        }

        int httpStatus = "CREATED".equals(problemAction)
                ? HttpStatus.CREATED.value()
                : HttpStatus.OK.value();

        SyncProblemResponse payload = new SyncProblemResponse(
                toProblemResponse(problem),
                solutionResponse,
                problemAction,
                solutionAction
        );
        String bodyJson = objectMapper.writeValueAsString(payload);

        idempotencyKeyRepository.save(new SyncIdempotencyKey(
                user, idempotencyKey, requestHash, httpStatus, bodyJson,
                Instant.now().truncatedTo(ChronoUnit.MICROS)
        ));

        return new SyncOutcome(httpStatus, bodyJson, false);
    }

    private static String validateIdempotencyKey(String rawKey) {
        if (rawKey == null) {
            throw new BadRequestException("Idempotency-Key header is required");
        }
        String trimmed = rawKey.trim();
        if (trimmed.isEmpty() || trimmed.length() > MAX_KEY_LENGTH) {
            throw new BadRequestException("Idempotency-Key must be between 1 and 128 characters");
        }
        for (int i = 0; i < trimmed.length(); i++) {
            char ch = trimmed.charAt(i);
            if (ch < 0x21 || ch > 0x7E) {
                throw new BadRequestException("Idempotency-Key must contain only printable ASCII characters");
            }
        }
        return trimmed;
    }

    private String computeCanonicalHash(SyncProblemRequest request) {
        List<String> sortedTopics = request.topics() == null
                ? List.of()
                : request.topics().stream().sorted(TOPIC_ORDER).toList();
        SyncProblemRequest canonical = new SyncProblemRequest(
                request.leetcodeNumber(),
                request.title(),
                request.url(),
                request.difficulty(),
                request.status(),
                sortedTopics,
                request.notes(),
                request.solution()
        );
        return TokenHashing.sha256Hex(objectMapper.writeValueAsString(canonical));
    }

    private User resolveUser(String email) {
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        return userRepository.findByEmail(normalizedEmail)
                .orElseThrow(InvalidCredentialsException::new);
    }

    private static Set<String> toTopicSet(List<String> topics) {
        return topics == null ? new LinkedHashSet<>() : new LinkedHashSet<>(topics);
    }

    private static ProblemResponse toProblemResponse(Problem problem) {
        List<String> sortedTopics = problem.getTopics().stream().sorted(TOPIC_ORDER).toList();
        return new ProblemResponse(
                problem.getId(),
                problem.getLeetcodeNumber(),
                problem.getTitle(),
                problem.getUrl(),
                problem.getDifficulty(),
                problem.getStatus(),
                sortedTopics,
                problem.getNotes(),
                problem.getSolvedAt(),
                problem.getCreatedAt(),
                problem.getUpdatedAt()
        );
    }

    private static SolutionResponse toSolutionResponse(Solution solution) {
        return new SolutionResponse(
                solution.getId(),
                solution.getProblem().getId(),
                solution.getTitle(),
                solution.getLanguage(),
                solution.getCode(),
                solution.getExplanation(),
                solution.getTimeComplexity(),
                solution.getSpaceComplexity(),
                solution.getCreatedAt(),
                solution.getUpdatedAt()
        );
    }
}
