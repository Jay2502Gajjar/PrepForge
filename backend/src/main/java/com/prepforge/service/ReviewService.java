package com.prepforge.service;

import com.prepforge.dto.DueReviewItemResponse;
import com.prepforge.dto.PagedResponse;
import com.prepforge.dto.ReviewLogResponse;
import com.prepforge.dto.ReviewStateResponse;
import com.prepforge.dto.SubmitReviewRequest;
import com.prepforge.entity.Problem;
import com.prepforge.entity.ProblemReviewState;
import com.prepforge.entity.ProblemStatus;
import com.prepforge.entity.ReviewLog;
import com.prepforge.entity.User;
import com.prepforge.exception.InvalidCredentialsException;
import com.prepforge.exception.ResourceNotFoundException;
import com.prepforge.repository.ProblemRepository;
import com.prepforge.repository.ProblemReviewStateRepository;
import com.prepforge.repository.ReviewLogRepository;
import com.prepforge.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

/**
 * Service managing SM-2 spaced-repetition review queues, submissions, and history logs.
 */
@Service
public class ReviewService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final String PROBLEM_NOT_FOUND = "Problem not found";

    private final ProblemRepository problemRepository;
    private final ProblemReviewStateRepository reviewStateRepository;
    private final ReviewLogRepository reviewLogRepository;
    private final UserRepository userRepository;

    public ReviewService(
            ProblemRepository problemRepository,
            ProblemReviewStateRepository reviewStateRepository,
            ReviewLogRepository reviewLogRepository,
            UserRepository userRepository
    ) {
        this.problemRepository = problemRepository;
        this.reviewStateRepository = reviewStateRepository;
        this.reviewLogRepository = reviewLogRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public PagedResponse<DueReviewItemResponse> getDueReviews(String userEmail, int page, int size) {
        User user = resolveUser(userEmail);
        int safePage = Math.max(0, page);
        int safeSize = Math.min(MAX_PAGE_SIZE, Math.max(1, size));
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

        Pageable pageable = PageRequest.of(
                safePage,
                safeSize,
                Sort.by(Sort.Order.asc("nextReviewAt"), Sort.Order.asc("problemId"))
        );

        Page<ProblemReviewState> duePage = reviewStateRepository
                .findByUserIdAndNextReviewAtLessThanEqual(user.getId(), now, pageable);

        List<DueReviewItemResponse> items = duePage.getContent().stream()
                .map(ReviewService::toDueItemResponse)
                .toList();

        return new PagedResponse<>(
                items,
                duePage.getNumber(),
                duePage.getSize(),
                duePage.getTotalElements(),
                duePage.getTotalPages()
        );
    }

    @Transactional
    public ReviewStateResponse submitReview(String userEmail, Long problemId, SubmitReviewRequest request) {
        User user = resolveUser(userEmail);
        Problem problem = findOwnedProblem(problemId, user.getId());
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

        ProblemReviewState state = reviewStateRepository.findByProblemIdAndUserId(problemId, user.getId())
                .orElseGet(() -> new ProblemReviewState(problem, user, now));

        int quality = request.quality();
        Sm2Scheduler.Sm2Result result = Sm2Scheduler.schedule(
                state.getRepetitions(),
                state.getIntervalDays(),
                state.getEaseFactor(),
                quality,
                now
        );

        state.applyReview(
                result.repetitions(),
                result.intervalDays(),
                result.easeFactor(),
                result.nextReviewAt(),
                now,
                quality
        );

        problem.applyStatus(quality >= 3 ? ProblemStatus.SOLVED : ProblemStatus.REVISION);
        problemRepository.save(problem);
        ProblemReviewState savedState = reviewStateRepository.save(state);

        reviewLogRepository.save(new ReviewLog(
                problem,
                user,
                quality,
                result.intervalDays(),
                result.easeFactor(),
                now
        ));

        return new ReviewStateResponse(
                problem.getId(),
                problem.getStatus(),
                savedState.getRepetitions(),
                savedState.getIntervalDays(),
                savedState.getEaseFactor(),
                savedState.getNextReviewAt(),
                savedState.getLastReviewedAt(),
                savedState.getLastQuality()
        );
    }

    @Transactional(readOnly = true)
    public List<ReviewLogResponse> getReviewHistory(String userEmail, Long problemId) {
        User user = resolveUser(userEmail);
        findOwnedProblem(problemId, user.getId());

        return reviewLogRepository.findByProblemIdAndUserIdOrderByReviewedAtDescIdDesc(problemId, user.getId())
                .stream()
                .map(ReviewService::toLogResponse)
                .toList();
    }

    private User resolveUser(String email) {
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        return userRepository.findByEmail(normalizedEmail)
                .orElseThrow(InvalidCredentialsException::new);
    }

    private Problem findOwnedProblem(Long problemId, Long userId) {
        return problemRepository.findByIdAndUserId(problemId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(PROBLEM_NOT_FOUND));
    }

    private static DueReviewItemResponse toDueItemResponse(ProblemReviewState state) {
        Problem problem = state.getProblem();
        return new DueReviewItemResponse(
                problem.getId(),
                problem.getLeetcodeNumber(),
                problem.getTitle(),
                problem.getDifficulty(),
                problem.getStatus(),
                state.getRepetitions(),
                state.getIntervalDays(),
                state.getEaseFactor(),
                state.getNextReviewAt(),
                state.getLastReviewedAt(),
                state.getLastQuality()
        );
    }

    private static ReviewLogResponse toLogResponse(ReviewLog log) {
        return new ReviewLogResponse(
                log.getId(),
                log.getProblem().getId(),
                log.getQuality(),
                log.getIntervalDaysAfter(),
                log.getEaseFactorAfter(),
                log.getReviewedAt()
        );
    }
}
