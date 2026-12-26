package com.prepforge.dto;

import java.time.Instant;

/**
 * Public representation of a problem solution.
 */
public record SolutionResponse(
        Long id,
        Long problemId,
        String title,
        String language,
        String code,
        String explanation,
        String timeComplexity,
        String spaceComplexity,
        Instant createdAt,
        Instant updatedAt
) {
}
