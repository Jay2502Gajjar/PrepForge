package com.prepforge.service;

import com.prepforge.dto.CreateProblemRequest;
import com.prepforge.dto.PagedResponse;
import com.prepforge.dto.ProblemResponse;
import com.prepforge.dto.UpdateProblemRequest;
import com.prepforge.dto.UpdateProblemStatusRequest;
import com.prepforge.entity.Difficulty;
import com.prepforge.entity.Problem;
import com.prepforge.entity.ProblemStatus;
import com.prepforge.entity.User;
import com.prepforge.exception.DuplicateResourceException;
import com.prepforge.exception.InvalidCredentialsException;
import com.prepforge.exception.ResourceNotFoundException;
import com.prepforge.repository.ProblemRepository;
import com.prepforge.repository.ProblemSpecifications;
import com.prepforge.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Service managing user-scoped LeetCode and custom coding problems.
 */
@Service
public class ProblemService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final String NOT_FOUND_MESSAGE = "Problem not found";
    private static final Comparator<String> TOPIC_ORDER =
            String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder());

    private final ProblemRepository problemRepository;
    private final UserRepository userRepository;

    public ProblemService(ProblemRepository problemRepository, UserRepository userRepository) {
        this.problemRepository = problemRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public ProblemResponse createProblem(String userEmail, CreateProblemRequest request) {
        User user = resolveUser(userEmail);

        if (request.leetcodeNumber() != null
                && problemRepository.existsByUserIdAndLeetcodeNumber(user.getId(), request.leetcodeNumber())) {
            throw new DuplicateResourceException(
                    "LeetCode problem #" + request.leetcodeNumber() + " already exists"
            );
        }

        Problem problem = new Problem(
                user,
                request.leetcodeNumber(),
                request.title(),
                request.url(),
                request.difficulty(),
                request.status() != null ? request.status() : ProblemStatus.UNSOLVED,
                toTopicSet(request.topics()),
                request.notes()
        );

        Problem saved = problemRepository.save(problem);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public PagedResponse<ProblemResponse> listProblems(
            String userEmail,
            ProblemStatus status,
            Difficulty difficulty,
            String topic,
            String search,
            int page,
            int size
    ) {
        User user = resolveUser(userEmail);
        int safePage = Math.max(0, page);
        int safeSize = Math.min(MAX_PAGE_SIZE, Math.max(1, size));

        Pageable pageable = PageRequest.of(
                safePage,
                safeSize,
                Sort.by(Sort.Order.desc("updatedAt"), Sort.Order.desc("id"))
        );
        Specification<Problem> spec = ProblemSpecifications.forUserWithFilters(
                user.getId(),
                status,
                difficulty,
                topic,
                search
        );

        Page<Problem> result = problemRepository.findAll(spec, pageable);
        List<ProblemResponse> items = result.getContent().stream()
                .map(ProblemService::toResponse)
                .toList();

        return new PagedResponse<>(
                items,
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    @Transactional(readOnly = true)
    public ProblemResponse getProblem(String userEmail, Long id) {
        User user = resolveUser(userEmail);
        Problem problem = findOwnedProblem(id, user.getId());
        return toResponse(problem);
    }

    @Transactional
    public ProblemResponse updateProblem(String userEmail, Long id, UpdateProblemRequest request) {
        User user = resolveUser(userEmail);
        Problem problem = findOwnedProblem(id, user.getId());

        if (request.leetcodeNumber() != null
                && problemRepository.existsByUserIdAndLeetcodeNumberAndIdNot(
                        user.getId(), request.leetcodeNumber(), id)) {
            throw new DuplicateResourceException(
                    "LeetCode problem #" + request.leetcodeNumber() + " already exists"
            );
        }

        problem.setLeetcodeNumber(request.leetcodeNumber());
        problem.setTitle(request.title());
        problem.setUrl(request.url());
        problem.setDifficulty(request.difficulty());
        problem.applyStatus(request.status());
        problem.replaceTopics(toTopicSet(request.topics()));
        problem.setNotes(request.notes());

        Problem saved = problemRepository.saveAndFlush(problem);
        return toResponse(saved);
    }

    @Transactional
    public ProblemResponse updateStatus(String userEmail, Long id, UpdateProblemStatusRequest request) {
        User user = resolveUser(userEmail);
        Problem problem = findOwnedProblem(id, user.getId());

        problem.applyStatus(request.status());
        Problem saved = problemRepository.saveAndFlush(problem);
        return toResponse(saved);
    }

    @Transactional
    public void deleteProblem(String userEmail, Long id) {
        User user = resolveUser(userEmail);
        Problem problem = findOwnedProblem(id, user.getId());
        problemRepository.delete(problem);
    }

    private User resolveUser(String email) {
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        return userRepository.findByEmail(normalizedEmail)
                .orElseThrow(InvalidCredentialsException::new);
    }

    private Problem findOwnedProblem(Long problemId, Long userId) {
        return problemRepository.findByIdAndUserId(problemId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_MESSAGE));
    }

    private static Set<String> toTopicSet(List<String> topics) {
        return topics == null ? new LinkedHashSet<>() : new LinkedHashSet<>(topics);
    }

    private static ProblemResponse toResponse(Problem problem) {
        List<String> sortedTopics = problem.getTopics().stream()
                .sorted(TOPIC_ORDER)
                .toList();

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
}
