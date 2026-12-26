package com.prepforge.service;

import com.prepforge.dto.CreateProblemRequest;
import com.prepforge.dto.ProblemResponse;
import com.prepforge.dto.UpdateProblemRequest;
import com.prepforge.dto.UpdateProblemStatusRequest;
import com.prepforge.entity.Difficulty;
import com.prepforge.entity.Problem;
import com.prepforge.entity.ProblemStatus;
import com.prepforge.entity.User;
import com.prepforge.exception.DuplicateResourceException;
import com.prepforge.exception.ResourceNotFoundException;
import com.prepforge.repository.ProblemRepository;
import com.prepforge.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProblemServiceTest {

    @Mock
    private ProblemRepository problemRepository;

    @Mock
    private UserRepository userRepository;

    private ProblemService problemService;
    private User userA;

    @BeforeEach
    void setUp() {
        problemService = new ProblemService(problemRepository, userRepository);
        userA = new User("alice", "alice@example.com", "hashed");
        ReflectionTestUtils.setField(userA, "id", 10L);
    }

    @Test
    void createProblemDefaultsToUnsolvedWithNullSolvedAt() {
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(userA));
        when(problemRepository.existsByUserIdAndLeetcodeNumber(10L, 1)).thenReturn(false);
        when(problemRepository.save(any(Problem.class))).thenAnswer(inv -> {
            Problem p = inv.getArgument(0);
            ReflectionTestUtils.setField(p, "id", 100L);
            return p;
        });

        ProblemResponse response = problemService.createProblem(
                "Alice@Example.com",
                new CreateProblemRequest(1, "Two Sum", "https://leetcode.com/problems/two-sum/",
                        Difficulty.EASY, null, List.of("Hash Table", "Array", "array"), "notes")
        );

        assertThat(response.id()).isEqualTo(100L);
        assertThat(response.status()).isEqualTo(ProblemStatus.UNSOLVED);
        assertThat(response.solvedAt()).isNull();
        assertThat(response.topics()).containsExactly("Array", "Hash Table");
    }

    @Test
    void createProblemWithSolvedSetsSolvedAt() {
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(userA));
        when(problemRepository.save(any(Problem.class))).thenAnswer(inv -> inv.getArgument(0));

        ProblemResponse response = problemService.createProblem(
                "alice@example.com",
                new CreateProblemRequest(null, "Custom Problem", null, Difficulty.MEDIUM, ProblemStatus.SOLVED, List.of(), null)
        );

        assertThat(response.leetcodeNumber()).isNull();
        assertThat(response.status()).isEqualTo(ProblemStatus.SOLVED);
        assertThat(response.solvedAt()).isNotNull();
        verify(problemRepository, never()).existsByUserIdAndLeetcodeNumber(any(), any());
    }

    @Test
    void createProblemRejectsDuplicateLeetcodeNumber() {
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(userA));
        when(problemRepository.existsByUserIdAndLeetcodeNumber(10L, 1)).thenReturn(true);

        assertThatThrownBy(() -> problemService.createProblem(
                "alice@example.com",
                new CreateProblemRequest(1, "Two Sum", null, Difficulty.EASY, null, List.of(), null)
        )).isInstanceOf(DuplicateResourceException.class)
                .hasMessage("LeetCode problem #1 already exists");

        verify(problemRepository, never()).save(any());
    }

    @Test
    void crossUserOperationsThrowResourceNotFound() {
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(userA));
        when(problemRepository.findByIdAndUserId(999L, 10L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> problemService.getProblem("alice@example.com", 999L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Problem not found");

        assertThatThrownBy(() -> problemService.updateProblem(
                "alice@example.com", 999L,
                new UpdateProblemRequest(1, "Title", null, Difficulty.EASY, ProblemStatus.SOLVED, List.of(), null)
        )).isInstanceOf(ResourceNotFoundException.class);

        assertThatThrownBy(() -> problemService.updateStatus(
                "alice@example.com", 999L, new UpdateProblemStatusRequest(ProblemStatus.SOLVED)
        )).isInstanceOf(ResourceNotFoundException.class);

        assertThatThrownBy(() -> problemService.deleteProblem("alice@example.com", 999L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void statusLifecycleSetsPreservesAndClearsSolvedAt() {
        Problem problem = new Problem(
                userA, 1, "Two Sum", null, Difficulty.EASY, ProblemStatus.UNSOLVED, Set.of("Array"), null
        );
        ReflectionTestUtils.setField(problem, "id", 55L);
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(userA));
        when(problemRepository.findByIdAndUserId(55L, 10L)).thenReturn(Optional.of(problem));
        when(problemRepository.saveAndFlush(any(Problem.class))).thenAnswer(inv -> inv.getArgument(0));

        ProblemResponse solved = problemService.updateStatus(
                "alice@example.com", 55L, new UpdateProblemStatusRequest(ProblemStatus.SOLVED)
        );
        Instant firstSolvedAt = solved.solvedAt();
        assertThat(firstSolvedAt).isNotNull();

        ProblemResponse revision = problemService.updateStatus(
                "alice@example.com", 55L, new UpdateProblemStatusRequest(ProblemStatus.REVISION)
        );
        assertThat(revision.solvedAt()).isEqualTo(firstSolvedAt);

        ProblemResponse unsolved = problemService.updateStatus(
                "alice@example.com", 55L, new UpdateProblemStatusRequest(ProblemStatus.UNSOLVED)
        );
        assertThat(unsolved.solvedAt()).isNull();
    }
}
