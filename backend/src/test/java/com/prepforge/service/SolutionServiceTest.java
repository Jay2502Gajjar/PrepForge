package com.prepforge.service;

import com.prepforge.dto.CreateSolutionRequest;
import com.prepforge.dto.SolutionResponse;
import com.prepforge.dto.UpdateSolutionRequest;
import com.prepforge.entity.Difficulty;
import com.prepforge.entity.Problem;
import com.prepforge.entity.ProblemStatus;
import com.prepforge.entity.Solution;
import com.prepforge.entity.User;
import com.prepforge.exception.ResourceNotFoundException;
import com.prepforge.repository.ProblemRepository;
import com.prepforge.repository.SolutionRepository;
import com.prepforge.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SolutionServiceTest {

    @Mock
    private SolutionRepository solutionRepository;

    @Mock
    private ProblemRepository problemRepository;

    @Mock
    private UserRepository userRepository;

    private SolutionService solutionService;
    private User alice;
    private Problem twoSum;

    @BeforeEach
    void setUp() {
        solutionService = new SolutionService(solutionRepository, problemRepository, userRepository);
        alice = new User("alice", "alice@example.com", "hashed");
        ReflectionTestUtils.setField(alice, "id", 10L);
        twoSum = new Problem(alice, 1, "Two Sum", null, Difficulty.EASY, ProblemStatus.SOLVED, Set.of("Array"), null);
        ReflectionTestUtils.setField(twoSum, "id", 100L);
    }

    @Test
    void createListUpdateDeleteSolution() {
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(alice));
        when(problemRepository.findByIdAndUserId(100L, 10L)).thenReturn(Optional.of(twoSum));
        when(solutionRepository.save(any(Solution.class))).thenAnswer(inv -> {
            Solution s = inv.getArgument(0);
            ReflectionTestUtils.setField(s, "id", 501L);
            return s;
        });

        SolutionResponse created = solutionService.createSolution(
                "Alice@Example.com",
                100L,
                new CreateSolutionRequest("Hash Map", "Java", "  return map;  ", "O(n) pass", "O(n)", "O(n)")
        );
        assertThat(created.id()).isEqualTo(501L);
        assertThat(created.problemId()).isEqualTo(100L);
        assertThat(created.code()).isEqualTo("  return map;  ");

        Solution existing = new Solution(twoSum, "Hash Map", "Java", "return map;", "O(n) pass", "O(n)", "O(n)");
        ReflectionTestUtils.setField(existing, "id", 501L);
        when(solutionRepository.findByProblemIdAndProblemUserIdOrderByCreatedAtAscIdAsc(100L, 10L))
                .thenReturn(List.of(existing));
        assertThat(solutionService.listSolutions("alice@example.com", 100L)).hasSize(1);

        when(solutionRepository.findByIdAndProblemIdAndProblemUserId(501L, 100L, 10L))
                .thenReturn(Optional.of(existing));
        when(solutionRepository.saveAndFlush(existing)).thenReturn(existing);
        SolutionResponse updated = solutionService.updateSolution(
                "alice@example.com",
                100L,
                501L,
                new UpdateSolutionRequest("Two Pointers", "Java", "return pair;", "Sort first", "O(n log n)", "O(1)")
        );
        assertThat(updated.title()).isEqualTo("Two Pointers");
        assertThat(updated.spaceComplexity()).isEqualTo("O(1)");

        solutionService.deleteSolution("alice@example.com", 100L, 501L);
        verify(solutionRepository).delete(existing);
    }

    @Test
    void crossUserProblemOrSolutionThrowsResourceNotFound() {
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(alice));
        when(problemRepository.findByIdAndUserId(999L, 10L)).thenReturn(Optional.empty());
        when(solutionRepository.findByIdAndProblemIdAndProblemUserId(888L, 100L, 10L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> solutionService.createSolution(
                "alice@example.com", 999L, new CreateSolutionRequest("T", "Java", "code", null, null, null)
        )).isInstanceOf(ResourceNotFoundException.class).hasMessage("Problem not found");

        assertThatThrownBy(() -> solutionService.listSolutions("alice@example.com", 999L))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage("Problem not found");

        assertThatThrownBy(() -> solutionService.updateSolution(
                "alice@example.com", 100L, 888L, new UpdateSolutionRequest("T", "Java", "code", null, null, null)
        )).isInstanceOf(ResourceNotFoundException.class).hasMessage("Solution not found");

        assertThatThrownBy(() -> solutionService.deleteSolution("alice@example.com", 100L, 888L))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage("Solution not found");
    }
}
