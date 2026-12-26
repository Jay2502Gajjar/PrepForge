package com.prepforge.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload for full replacement update ({@code PUT}) of a solution.
 */
public record UpdateSolutionRequest(
        @NotBlank(message = "Title is required")
        @Size(max = 150, message = "Title must not exceed 150 characters")
        String title,

        @NotBlank(message = "Language is required")
        @Size(max = 40, message = "Language must not exceed 40 characters")
        String language,

        @NotBlank(message = "Code is required")
        @Size(max = 50000, message = "Code must not exceed 50000 characters")
        String code,

        @Size(max = 20000, message = "Explanation must not exceed 20000 characters")
        String explanation,

        @Size(max = 50, message = "Time complexity must not exceed 50 characters")
        String timeComplexity,

        @Size(max = 50, message = "Space complexity must not exceed 50 characters")
        String spaceComplexity
) {
    public UpdateSolutionRequest {
        if (title != null) {
            title = title.trim();
        }
        if (language != null) {
            language = language.trim();
        }
        explanation = CreateProblemRequest.normalizeOptionalText(explanation);
        timeComplexity = CreateProblemRequest.normalizeOptionalText(timeComplexity);
        spaceComplexity = CreateProblemRequest.normalizeOptionalText(spaceComplexity);
    }
}
