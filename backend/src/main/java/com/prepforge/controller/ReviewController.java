package com.prepforge.controller;

import com.prepforge.dto.DueReviewItemResponse;
import com.prepforge.dto.PagedResponse;
import com.prepforge.dto.ReviewLogResponse;
import com.prepforge.dto.ReviewStateResponse;
import com.prepforge.dto.SubmitReviewRequest;
import com.prepforge.service.ReviewService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST controller exposing SM-2 spaced-repetition review endpoints.
 */
@RestController
@RequestMapping("/api/reviews")
public class ReviewController {

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @GetMapping("/due")
    public ResponseEntity<PagedResponse<DueReviewItemResponse>> getDueReviews(
            Authentication authentication,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(reviewService.getDueReviews(authentication.getName(), page, size));
    }

    @PostMapping("/{problemId}")
    public ResponseEntity<ReviewStateResponse> submitReview(
            Authentication authentication,
            @PathVariable Long problemId,
            @Valid @RequestBody SubmitReviewRequest request
    ) {
        return ResponseEntity.ok(reviewService.submitReview(authentication.getName(), problemId, request));
    }

    @GetMapping("/{problemId}/history")
    public ResponseEntity<List<ReviewLogResponse>> getReviewHistory(
            Authentication authentication,
            @PathVariable Long problemId
    ) {
        return ResponseEntity.ok(reviewService.getReviewHistory(authentication.getName(), problemId));
    }
}
