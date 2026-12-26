package com.prepforge.dto;

import com.prepforge.entity.ProblemStatus;
import jakarta.validation.constraints.NotNull;

/**
 * Request payload for updating only a problem's progress status.
 */
public record UpdateProblemStatusRequest(
        @NotNull(message = "Status is required")
        ProblemStatus status
) {
}
