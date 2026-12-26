package com.prepforge.dto;

import java.time.Instant;

/**
 * Immutable historical review log entry returned by {@code GET /api/reviews/{problemId}/history}.
 */
public record ReviewLogResponse(
        Long id,
        Long problemId,
        int quality,
        int intervalDaysAfter,
        double easeFactorAfter,
        Instant reviewedAt
) {
}
