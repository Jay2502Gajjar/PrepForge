package com.prepforge.dto;

import com.prepforge.entity.Difficulty;
import com.prepforge.entity.ProblemStatus;

import java.time.Instant;

/**
 * Entry returned by {@code GET /api/reviews/due}.
 */
public record DueReviewItemResponse(
        Long problemId,
        Integer leetcodeNumber,
        String title,
        Difficulty difficulty,
        ProblemStatus status,
        int repetitions,
        int intervalDays,
        double easeFactor,
        Instant nextReviewAt,
        Instant lastReviewedAt,
        Integer lastQuality
) {
}
