package com.prepforge.dto;

import com.prepforge.entity.Difficulty;
import com.prepforge.entity.ProblemStatus;

import java.time.Instant;
import java.util.List;

/**
 * Full-text search result item returned by {@code GET /api/problems/search}.
 */
public record ProblemSearchResultResponse(
        Long id,
        Integer leetcodeNumber,
        String title,
        String url,
        Difficulty difficulty,
        ProblemStatus status,
        List<String> topics,
        String notes,
        Instant solvedAt,
        Instant createdAt,
        Instant updatedAt,
        double rank
) {
}
