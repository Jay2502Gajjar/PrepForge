package com.prepforge.dto;

import com.prepforge.entity.TokenScope;

import java.time.Instant;
import java.util.List;

/**
 * Safe PAT metadata representation (never includes {@code tokenHash} or raw token).
 */
public record PatResponse(
        Long id,
        String name,
        String tokenPrefix,
        List<TokenScope> scopes,
        Instant lastUsedAt,
        Instant expiresAt,
        Instant revokedAt,
        Instant createdAt
) {
}
