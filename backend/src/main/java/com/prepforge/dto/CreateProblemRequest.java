package com.prepforge.dto;

import com.prepforge.entity.Difficulty;
import com.prepforge.entity.ProblemStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Request payload for creating a tracked LeetCode or custom coding problem.
 */
public record CreateProblemRequest(
        @Positive(message = "LeetCode number must be positive")
        Integer leetcodeNumber,

        @NotBlank(message = "Title is required")
        @Size(max = 200, message = "Title must not exceed 200 characters")
        String title,

        @Size(max = 500, message = "URL must not exceed 500 characters")
        @Pattern(regexp = "^https?://\\S+$", message = "URL must start with http:// or https://")
        String url,

        @NotNull(message = "Difficulty is required")
        Difficulty difficulty,

        ProblemStatus status,

        @Size(max = 20, message = "At most 20 topics are allowed")
        List<@NotBlank(message = "Topic must not be blank") @Size(max = 50, message = "Topic must not exceed 50 characters") String> topics,

        @Size(max = 10000, message = "Notes must not exceed 10000 characters")
        String notes
) {
    public CreateProblemRequest {
        if (title != null) {
            title = title.trim();
        }
        url = normalizeOptionalText(url);
        notes = normalizeOptionalText(notes);
        topics = normalizeTopics(topics);
    }

    static String normalizeOptionalText(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    static List<String> normalizeTopics(List<String> rawTopics) {
        if (rawTopics == null) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        Set<String> seenLower = new LinkedHashSet<>();
        for (String item : rawTopics) {
            if (item == null) {
                result.add(null);
                continue;
            }
            String trimmed = item.trim();
            if (trimmed.isEmpty()) {
                result.add(trimmed);
                continue;
            }
            String key = trimmed.toLowerCase(Locale.ROOT);
            if (seenLower.add(key)) {
                result.add(trimmed);
            }
        }
        return result;
    }
}
