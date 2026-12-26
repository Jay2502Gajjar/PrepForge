package com.prepforge.service;

import com.prepforge.dto.DueReviewItemResponse;
import com.prepforge.dto.PagedResponse;
import com.prepforge.dto.ReviewLogResponse;
import com.prepforge.dto.ReviewStateResponse;
import com.prepforge.dto.SubmitReviewRequest;
import com.prepforge.entity.Difficulty;
import com.prepforge.entity.Problem;
import com.prepforge.entity.ProblemReviewState;
import com.prepforge.entity.ProblemStatus;
import com.prepforge.entity.ReviewLog;
import com.prepforge.entity.User;
import com.prepforge.exception.ResourceNotFoundException;
import com.prepforge.repository.ProblemRepository;
import com.prepforge.repository.ProblemReviewStateRepository;
import com.prepforge.repository.ReviewLogRepository;
import com.prepforge.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReviewServiceTest {

    @Mock
    private ProblemRepository problemRepository;

    @Mock
    private ProblemReviewStateRepository reviewStateRepository;

    @Mock
    private ReviewLogRepository reviewLogRepository;

    @Mock
    private UserRepository userRepository;

    private ReviewService reviewService;
    private User alice;
    private Problem twoSum;

    @BeforeEach
    void setUp() {
        reviewService = new ReviewService(
                problemRepository, reviewStateRepository, reviewLogRepository, userRepository
        );
        alice = new User("alice", "alice@example.com", "hashed");
        ReflectionTestUtils.setField(alice, "id", 10L);
        twoSum = new Problem(alice, 1, "Two Sum", null, Difficulty.EASY, ProblemStatus.UNSOLVED, Set.of("Array"), null);
        ReflectionTestUtils.setField(twoSum, "id", 100L);
    }

    @Test
    void submitReviewCreatesStateSetsSolvedAndAppendsLogOnSuccess() {
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(alice));
        when(problemRepository.findByIdAndUserId(100L, 10L)).thenReturn(Optional.of(twoSum));
        when(reviewStateRepository.findByProblemIdAndUserId(100L, 10L)).thenReturn(Optional.empty());
        when(reviewStateRepository.save(any(ProblemReviewState.class))).thenAnswer(inv -> inv.getArgument(0));
        when(reviewLogRepository.save(any(ReviewLog.class))).thenAnswer(inv -> inv.getArgument(0));

        ReviewStateResponse response = reviewService.submitReview(
                "alice@example.com", 100L, new SubmitReviewRequest(5)
        );

        assertThat(response.problemId()).isEqualTo(100L);
        assertThat(response.problemStatus()).isEqualTo(ProblemStatus.SOLVED);
        assertThat(response.repetitions()).isEqualTo(1);
        assertThat(response.intervalDays()).isEqualTo(1);
        assertThat(response.lastQuality()).isEqualTo(5);
        assertThat(twoSum.getStatus()).isEqualTo(ProblemStatus.SOLVED);
        assertThat(twoSum.getSolvedAt()).isNotNull();

        ArgumentCaptor<ReviewLog> logCaptor = ArgumentCaptor.forClass(ReviewLog.class);
        verify(reviewLogRepository).save(logCaptor.capture());
        assertThat(logCaptor.getValue().getQuality()).isEqualTo(5);
        assertThat(logCaptor.getValue().getIntervalDaysAfter()).isEqualTo(1);
    }

    @Test
    void submitReviewResetsRepsAndSetsRevisionOnFailedRecall() {
        ProblemReviewState state = new ProblemReviewState(twoSum, alice, Instant.now());
        state.applyReview(3, 15, 2.5, Instant.now(), Instant.now(), 4);
        twoSum.applyStatus(ProblemStatus.SOLVED);
        Instant previousSolvedAt = twoSum.getSolvedAt();

        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(alice));
        when(problemRepository.findByIdAndUserId(100L, 10L)).thenReturn(Optional.of(twoSum));
        when(reviewStateRepository.findByProblemIdAndUserId(100L, 10L)).thenReturn(Optional.of(state));
        when(reviewStateRepository.save(any(ProblemReviewState.class))).thenAnswer(inv -> inv.getArgument(0));
        when(reviewLogRepository.save(any(ReviewLog.class))).thenAnswer(inv -> inv.getArgument(0));

        ReviewStateResponse response = reviewService.submitReview(
                "alice@example.com", 100L, new SubmitReviewRequest(2)
        );

        assertThat(response.problemStatus()).isEqualTo(ProblemStatus.REVISION);
        assertThat(response.repetitions()).isEqualTo(0);
        assertThat(response.intervalDays()).isEqualTo(1);
        assertThat(twoSum.getSolvedAt()).isEqualTo(previousSolvedAt);
    }

    @Test
    void getDueReviewsAndHistoryReturnUserScopedData() {
        Instant dueAt = Instant.parse("2026-12-25T10:00:00Z");
        ProblemReviewState state = new ProblemReviewState(twoSum, alice, dueAt);
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(alice));
        when(reviewStateRepository.findByUserIdAndNextReviewAtLessThanEqual(eq(10L), any(Instant.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(state)));

        PagedResponse<DueReviewItemResponse> due = reviewService.getDueReviews("alice@example.com", 0, 20);
        assertThat(due.totalElements()).isEqualTo(1);
        assertThat(due.items().getFirst().title()).isEqualTo("Two Sum");

        ReviewLog log = new ReviewLog(twoSum, alice, 4, 6, 2.5, dueAt);
        ReflectionTestUtils.setField(log, "id", 77L);
        when(problemRepository.findByIdAndUserId(100L, 10L)).thenReturn(Optional.of(twoSum));
        when(reviewLogRepository.findByProblemIdAndUserIdOrderByReviewedAtDescIdDesc(100L, 10L))
                .thenReturn(List.of(log));

        List<ReviewLogResponse> history = reviewService.getReviewHistory("alice@example.com", 100L);
        assertThat(history).hasSize(1);
        assertThat(history.getFirst().quality()).isEqualTo(4);
    }

    @Test
    void crossUserReviewAndHistoryThrowResourceNotFound() {
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(alice));
        when(problemRepository.findByIdAndUserId(999L, 10L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> reviewService.submitReview("alice@example.com", 999L, new SubmitReviewRequest(4)))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage("Problem not found");

        assertThatThrownBy(() -> reviewService.getReviewHistory("alice@example.com", 999L))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage("Problem not found");
    }
}
