package com.prepforge.dto;

import com.prepforge.entity.Difficulty;
import com.prepforge.entity.ProblemStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Request payload for full replacement update ({@code PUT}) of a tracked problem.
 */
public record UpdateProblemRequest(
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

        @NotNull(message = "Status is required")
        ProblemStatus status,

        @Size(max = 20, message = "At most 20 topics are allowed")
        List<@NotBlank(message = "Topic must not be blank") @Size(max = 50, message = "Topic must not exceed 50 characters") String> topics,

        @Size(max = 10000, message = "Notes must not exceed 10000 characters")
        String notes
) {
    public UpdateProblemRequest {
        if (title != null) {
            title = title.trim();
        }
        url = CreateProblemRequest.normalizeOptionalText(url);
        notes = CreateProblemRequest.normalizeOptionalText(notes);
        topics = CreateProblemRequest.normalizeTopics(topics);
    }
}
