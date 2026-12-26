package com.prepforge.controller;

import com.prepforge.dto.CreateProblemRequest;
import com.prepforge.dto.PagedResponse;
import com.prepforge.dto.ProblemResponse;
import com.prepforge.dto.ProblemSearchResultResponse;
import com.prepforge.dto.UpdateProblemRequest;
import com.prepforge.dto.UpdateProblemStatusRequest;
import com.prepforge.entity.Difficulty;
import com.prepforge.entity.ProblemStatus;
import com.prepforge.service.ProblemSearchService;
import com.prepforge.service.ProblemService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing authenticated, user-scoped CRUD and filtering endpoints for problems.
 */
@RestController
@RequestMapping("/api/problems")
@Validated
public class ProblemController {

    private final ProblemService problemService;
    private final ProblemSearchService problemSearchService;

    public ProblemController(ProblemService problemService, ProblemSearchService problemSearchService) {
        this.problemService = problemService;
        this.problemSearchService = problemSearchService;
    }

    @PostMapping
    public ResponseEntity<ProblemResponse> createProblem(
            Authentication authentication,
            @Valid @RequestBody CreateProblemRequest request
    ) {
        ProblemResponse response = problemService.createProblem(authentication.getName(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<PagedResponse<ProblemResponse>> listProblems(
            Authentication authentication,
            @RequestParam(required = false) ProblemStatus status,
            @RequestParam(required = false) Difficulty difficulty,
            @RequestParam(required = false) String topic,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        PagedResponse<ProblemResponse> response = problemService.listProblems(
                authentication.getName(),
                status,
                difficulty,
                topic,
                search,
                page,
                size
        );
        return ResponseEntity.ok(response);
    }

    @GetMapping("/search")
    public ResponseEntity<PagedResponse<ProblemSearchResultResponse>> searchProblems(
            Authentication authentication,
            @RequestParam @NotBlank(message = "Search query is required")
            @Size(max = 200, message = "Search query must not exceed 200 characters") String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(problemSearchService.search(authentication.getName(), q, page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ProblemResponse> getProblem(
            Authentication authentication,
            @PathVariable Long id
    ) {
        ProblemResponse response = problemService.getProblem(authentication.getName(), id);
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{id}")
    public ResponseEntity<ProblemResponse> updateProblem(
            Authentication authentication,
            @PathVariable Long id,
            @Valid @RequestBody UpdateProblemRequest request
    ) {
        ProblemResponse response = problemService.updateProblem(authentication.getName(), id, request);
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<ProblemResponse> updateStatus(
            Authentication authentication,
            @PathVariable Long id,
            @Valid @RequestBody UpdateProblemStatusRequest request
    ) {
        ProblemResponse response = problemService.updateStatus(authentication.getName(), id, request);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteProblem(
            Authentication authentication,
            @PathVariable Long id
    ) {
        problemService.deleteProblem(authentication.getName(), id);
        return ResponseEntity.noContent().build();
    }
}
