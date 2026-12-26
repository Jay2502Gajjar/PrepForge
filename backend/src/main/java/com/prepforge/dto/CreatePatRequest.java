package com.prepforge.dto;

import com.prepforge.entity.TokenScope;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Request payload for minting a scoped Personal Access Token (PAT).
 */
public record CreatePatRequest(
        @NotBlank(message = "Token name is required")
        @Size(max = 100, message = "Token name must not exceed 100 characters")
        String name,

        @NotEmpty(message = "At least one scope is required")
        List<@NotNull(message = "Scope must not be null") TokenScope> scopes,

        @Min(value = 1, message = "expiresInDays must be at least 1")
        @Max(value = 365, message = "expiresInDays must not exceed 365")
        Integer expiresInDays
) {
    public CreatePatRequest {
        if (name != null) {
            name = name.trim();
        }
    }
}
