package com.prepforge.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Stores SHA-256 hashes of scoped, revocable Personal Access Tokens (PATs).
 */
@Entity
@Table(
        name = "personal_access_tokens",
        indexes = {
                @Index(name = "idx_pats_user_id", columnList = "user_id")
        }
)
public class PersonalAccessToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "token_prefix", nullable = false, length = 20)
    private String tokenPrefix;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(nullable = false, length = 200)
    private String scopes;

    @Column(name = "last_used_at")
    private Instant lastUsedAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PersonalAccessToken() {
        // Required by JPA
    }

    public PersonalAccessToken(
            User user,
            String name,
            String tokenPrefix,
            String tokenHash,
            String scopes,
            Instant expiresAt,
            Instant createdAt
    ) {
        this.user = user;
        this.name = name;
        this.tokenPrefix = tokenPrefix;
        this.tokenHash = tokenHash;
        this.scopes = scopes;
        this.expiresAt = expiresAt != null ? expiresAt.truncatedTo(ChronoUnit.MICROS) : null;
        this.createdAt = createdAt.truncatedTo(ChronoUnit.MICROS);
    }

    public void revoke(Instant now) {
        if (this.revokedAt == null) {
            this.revokedAt = now.truncatedTo(ChronoUnit.MICROS);
        }
    }

    public void markUsed(Instant now) {
        this.lastUsedAt = now.truncatedTo(ChronoUnit.MICROS);
    }

    public boolean isRevoked() {
        return revokedAt != null;
    }

    public boolean isExpired(Instant now) {
        return expiresAt != null && !expiresAt.isAfter(now);
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public String getName() {
        return name;
    }

    public String getTokenPrefix() {
        return tokenPrefix;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public String getScopes() {
        return scopes;
    }

    public Instant getLastUsedAt() {
        return lastUsedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
