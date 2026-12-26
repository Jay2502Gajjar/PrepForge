package com.prepforge.service;

import com.prepforge.dto.CreateSolutionRequest;
import com.prepforge.dto.SolutionResponse;
import com.prepforge.dto.UpdateSolutionRequest;
import com.prepforge.entity.Problem;
import com.prepforge.entity.Solution;
import com.prepforge.entity.User;
import com.prepforge.exception.InvalidCredentialsException;
import com.prepforge.exception.ResourceNotFoundException;
import com.prepforge.repository.ProblemRepository;
import com.prepforge.repository.SolutionRepository;
import com.prepforge.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

/**
 * Service managing multiple user-scoped solutions/approaches per {@link Problem}.
 */
@Service
public class SolutionService {

    private static final String PROBLEM_NOT_FOUND = "Problem not found";
    private static final String SOLUTION_NOT_FOUND = "Solution not found";

    private final SolutionRepository solutionRepository;
    private final ProblemRepository problemRepository;
    private final UserRepository userRepository;

    public SolutionService(
            SolutionRepository solutionRepository,
            ProblemRepository problemRepository,
            UserRepository userRepository
    ) {
        this.solutionRepository = solutionRepository;
        this.problemRepository = problemRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public SolutionResponse createSolution(String userEmail, Long problemId, CreateSolutionRequest request) {
        User user = resolveUser(userEmail);
        Problem problem = findOwnedProblem(problemId, user.getId());

        Solution solution = new Solution(
                problem,
                request.title(),
                request.language(),
                request.code(),
                request.explanation(),
                request.timeComplexity(),
                request.spaceComplexity()
        );

        Solution saved = solutionRepository.save(solution);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<SolutionResponse> listSolutions(String userEmail, Long problemId) {
        User user = resolveUser(userEmail);
        findOwnedProblem(problemId, user.getId());

        return solutionRepository.findByProblemIdAndProblemUserIdOrderByCreatedAtAscIdAsc(problemId, user.getId())
                .stream()
                .map(SolutionService::toResponse)
                .toList();
    }

    @Transactional
    public SolutionResponse updateSolution(
            String userEmail,
            Long problemId,
            Long solutionId,
            UpdateSolutionRequest request
    ) {
        User user = resolveUser(userEmail);
        Solution solution = findOwnedSolution(solutionId, problemId, user.getId());

        solution.setTitle(request.title());
        solution.setLanguage(request.language());
        solution.setCode(request.code());
        solution.setExplanation(request.explanation());
        solution.setTimeComplexity(request.timeComplexity());
        solution.setSpaceComplexity(request.spaceComplexity());

        Solution saved = solutionRepository.saveAndFlush(solution);
        return toResponse(saved);
    }

    @Transactional
    public void deleteSolution(String userEmail, Long problemId, Long solutionId) {
        User user = resolveUser(userEmail);
        Solution solution = findOwnedSolution(solutionId, problemId, user.getId());
        solutionRepository.delete(solution);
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

    private Solution findOwnedSolution(Long solutionId, Long problemId, Long userId) {
        return solutionRepository.findByIdAndProblemIdAndProblemUserId(solutionId, problemId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(SOLUTION_NOT_FOUND));
    }

    private static SolutionResponse toResponse(Solution solution) {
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
