package com.prepforge.dto;

import com.prepforge.entity.ProblemStatus;

import java.time.Instant;

/**
 * Response returned after submitting an SM-2 review.
 */
public record ReviewStateResponse(
        Long problemId,
        ProblemStatus problemStatus,
        int repetitions,
        int intervalDays,
        double easeFactor,
        Instant nextReviewAt,
        Instant lastReviewedAt,
        Integer lastQuality
) {
}
