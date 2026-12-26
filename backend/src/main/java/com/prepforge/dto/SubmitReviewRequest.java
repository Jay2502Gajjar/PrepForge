package com.prepforge.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Request payload for submitting an SM-2 recall quality score ({@code 0..5}).
 */
public record SubmitReviewRequest(
        @NotNull(message = "Quality is required")
        @Min(value = 0, message = "Quality must be between 0 and 5")
        @Max(value = 5, message = "Quality must be between 0 and 5")
        Integer quality
) {
}
