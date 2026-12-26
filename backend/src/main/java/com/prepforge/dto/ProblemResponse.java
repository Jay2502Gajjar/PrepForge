package com.prepforge.dto;

import com.prepforge.entity.Difficulty;
import com.prepforge.entity.ProblemStatus;

import java.time.Instant;
import java.util.List;

/**
 * Public response representation of a tracked problem. Never includes owning {@code User} details.
 */
public record ProblemResponse(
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
        Instant updatedAt
) {
}
