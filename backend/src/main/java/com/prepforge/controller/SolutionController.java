package com.prepforge.controller;

import com.prepforge.dto.CreateSolutionRequest;
import com.prepforge.dto.SolutionResponse;
import com.prepforge.dto.UpdateSolutionRequest;
import com.prepforge.service.SolutionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST controller exposing CRUD endpoints for solutions attached to a user's problem.
 */
@RestController
@RequestMapping("/api/problems/{problemId}/solutions")
public class SolutionController {

    private final SolutionService solutionService;

    public SolutionController(SolutionService solutionService) {
        this.solutionService = solutionService;
    }

    @PostMapping
    public ResponseEntity<SolutionResponse> createSolution(
            Authentication authentication,
            @PathVariable Long problemId,
            @Valid @RequestBody CreateSolutionRequest request
    ) {
        SolutionResponse response = solutionService.createSolution(
                authentication.getName(), problemId, request
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<List<SolutionResponse>> listSolutions(
            Authentication authentication,
            @PathVariable Long problemId
    ) {
        return ResponseEntity.ok(solutionService.listSolutions(authentication.getName(), problemId));
    }

    @PutMapping("/{solutionId}")
    public ResponseEntity<SolutionResponse> updateSolution(
            Authentication authentication,
            @PathVariable Long problemId,
            @PathVariable Long solutionId,
            @Valid @RequestBody UpdateSolutionRequest request
    ) {
        SolutionResponse response = solutionService.updateSolution(
                authentication.getName(), problemId, solutionId, request
        );
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{solutionId}")
    public ResponseEntity<Void> deleteSolution(
            Authentication authentication,
            @PathVariable Long problemId,
            @PathVariable Long solutionId
    ) {
        solutionService.deleteSolution(authentication.getName(), problemId, solutionId);
        return ResponseEntity.noContent().build();
    }
}
