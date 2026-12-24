package com.prepforge.dto;

import java.time.Instant;

/**
 * Public user representation returned by registration and user-facing endpoints.
 */
public record UserResponse(
        Long id,
        String username,
        String email,
        Instant createdAt
) {
}
