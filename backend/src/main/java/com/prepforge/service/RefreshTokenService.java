package com.prepforge.service;

import com.prepforge.dto.AuthResponse;
import com.prepforge.dto.UserResponse;
import com.prepforge.entity.RefreshToken;
import com.prepforge.entity.User;
import com.prepforge.exception.InvalidRefreshTokenException;
import com.prepforge.repository.RefreshTokenRepository;
import com.prepforge.repository.UserRepository;
import com.prepforge.security.JwtService;
import com.prepforge.security.TokenHashing;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Manages rotating refresh tokens with family-based reuse detection and {@code HttpOnly} cookies.
 */
@Service
public class RefreshTokenService {

    public static final String REFRESH_COOKIE_NAME = "pf_refresh";
    public static final String REFRESH_COOKIE_PATH = "/api/auth";
    private static final int TOKEN_BYTES = 32;

    private final RefreshTokenRepository refreshTokenRepository;
    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final long refreshExpirationMs;
    private final boolean cookieSecure;

    public RefreshTokenService(
            RefreshTokenRepository refreshTokenRepository,
            UserRepository userRepository,
            JwtService jwtService,
            @Value("${jwt.refresh-expiration-ms}") long refreshExpirationMs,
            @Value("${app.cookie.secure:false}") boolean cookieSecure
    ) {
        if (refreshExpirationMs <= 0) {
            throw new IllegalStateException("jwt.refresh-expiration-ms must be positive");
        }
        this.refreshTokenRepository = refreshTokenRepository;
        this.userRepository = userRepository;
        this.jwtService = jwtService;
        this.refreshExpirationMs = refreshExpirationMs;
        this.cookieSecure = cookieSecure;
    }

    public record RotationResult(AuthResponse authResponse, String rawRefreshToken) {
    }

    @Transactional
    public String issueForLogin(User user) {
        return createTokenForUser(user);
    }

    @Transactional
    public String issueForUserId(Long userId) {
        return createTokenForUser(userRepository.getReferenceById(userId));
    }

    private String createTokenForUser(User user) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        String rawToken = TokenHashing.generateOpaqueToken(TOKEN_BYTES);
        String hash = TokenHashing.sha256Hex(rawToken);
        UUID familyId = UUID.randomUUID();

        RefreshToken entity = new RefreshToken(
                user, familyId, hash, now.plusMillis(refreshExpirationMs), now
        );
        refreshTokenRepository.save(entity);
        return rawToken;
    }

    /**
     * Rotates a valid refresh token within the same {@code familyId}.
     * Uses {@code noRollbackFor} so family-wide revocation on reuse detection ALWAYS commits.
     */
    @Transactional(noRollbackFor = InvalidRefreshTokenException.class)
    public RotationResult rotate(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new InvalidRefreshTokenException("Refresh token is missing");
        }

        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        String hash = TokenHashing.sha256Hex(rawRefreshToken.trim());

        RefreshToken existing = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new InvalidRefreshTokenException("Invalid refresh token"));

        if (existing.isRevoked()) {
            refreshTokenRepository.revokeFamily(existing.getFamilyId(), now);
            throw new InvalidRefreshTokenException("Refresh token reuse detected; session revoked");
        }

        if (existing.isExpired(now)) {
            existing.revoke(now);
            refreshTokenRepository.save(existing);
            throw new InvalidRefreshTokenException("Refresh token expired");
        }

        User user = existing.getUser();
        String newRawToken = TokenHashing.generateOpaqueToken(TOKEN_BYTES);
        String newHash = TokenHashing.sha256Hex(newRawToken);
        RefreshToken replacement = refreshTokenRepository.save(new RefreshToken(
                user, existing.getFamilyId(), newHash, now.plusMillis(refreshExpirationMs), now
        ));

        existing.markReplacedBy(replacement, now);
        refreshTokenRepository.save(existing);

        String accessToken = jwtService.generateToken(user.getEmail());
        UserResponse userResponse = new UserResponse(
                user.getId(), user.getUsername(), user.getEmail(), user.getCreatedAt()
        );
        AuthResponse authResponse = AuthResponse.bearer(
                accessToken, jwtService.getExpirationSeconds(), userResponse
        );
        return new RotationResult(authResponse, newRawToken);
    }

    @Transactional
    public void revokeFamilyForToken(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        String hash = TokenHashing.sha256Hex(rawRefreshToken.trim());
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        refreshTokenRepository.findByTokenHash(hash)
                .ifPresent(token -> refreshTokenRepository.revokeFamily(token.getFamilyId(), now));
    }

    public ResponseCookie buildRefreshCookie(String rawToken) {
        return ResponseCookie.from(REFRESH_COOKIE_NAME, rawToken)
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")
                .path(REFRESH_COOKIE_PATH)
                .maxAge(Duration.ofMillis(refreshExpirationMs))
                .build();
    }

    public ResponseCookie buildClearCookie() {
        return ResponseCookie.from(REFRESH_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")
                .path(REFRESH_COOKIE_PATH)
                .maxAge(Duration.ZERO)
                .build();
    }
}
