package com.prepforge.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Base64;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String VALID_BASE64_SECRET =
            "dGVzdC1vbmx5LXByZXBmb3JnZS1qd3Qtc2VjcmV0LWtleS0zMmJ5dGVz";
    private static final String OTHER_BASE64_SECRET =
            "YW5vdGhlci10ZXN0LW9ubHktand0LXNlY3JldC1rZXktMzJieXRlcw==";
    private static final long ONE_HOUR_MS = 3_600_000L;

    @Test
    void generateAndValidateTokenExtractsEmailSubject() {
        JwtService jwtService = new JwtService(VALID_BASE64_SECRET, ONE_HOUR_MS);
        UserDetails userDetails = User.withUsername("alice@example.com")
                .password("ignored")
                .authorities(List.of())
                .build();

        String token = jwtService.generateToken("alice@example.com");

        assertThat(jwtService.extractSubject(token)).isEqualTo("alice@example.com");
        assertThat(jwtService.isTokenValid(token, userDetails)).isTrue();

        Claims claims = Jwts.parser()
                .verifyWith(Keys.hmacShaKeyFor(Base64.getDecoder().decode(VALID_BASE64_SECRET)))
                .build()
                .parseSignedClaims(token)
                .getPayload();
        assertThat(claims.getIssuedAt()).isNotNull();
        assertThat(claims.getExpiration()).isAfter(new Date());
        assertThat(claims).doesNotContainKey("passwordHash").doesNotContainKey("password");
    }

    @Test
    void rejectsTamperedSignature() {
        JwtService signer = new JwtService(VALID_BASE64_SECRET, ONE_HOUR_MS);
        JwtService otherKeyService = new JwtService(OTHER_BASE64_SECRET, ONE_HOUR_MS);
        UserDetails userDetails = User.withUsername("alice@example.com")
                .password("ignored")
                .authorities(List.of())
                .build();

        String token = signer.generateToken("alice@example.com");

        assertThat(otherKeyService.isTokenValid(token, userDetails)).isFalse();
        assertThatThrownBy(() -> otherKeyService.extractSubject(token))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsExpiredToken() {
        JwtService jwtService = new JwtService(VALID_BASE64_SECRET, ONE_HOUR_MS);
        UserDetails userDetails = User.withUsername("alice@example.com")
                .password("ignored")
                .authorities(List.of())
                .build();

        Date past = new Date(System.currentTimeMillis() - 60_000L);
        String expiredToken = Jwts.builder()
                .subject("alice@example.com")
                .issuedAt(new Date(System.currentTimeMillis() - 120_000L))
                .expiration(past)
                .signWith(Keys.hmacShaKeyFor(Base64.getDecoder().decode(VALID_BASE64_SECRET)), Jwts.SIG.HS256)
                .compact();

        assertThat(jwtService.isTokenValid(expiredToken, userDetails)).isFalse();
        assertThatThrownBy(() -> jwtService.extractSubject(expiredToken))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsTokenForDifferentUser() {
        JwtService jwtService = new JwtService(VALID_BASE64_SECRET, ONE_HOUR_MS);
        UserDetails otherUser = User.withUsername("bob@example.com")
                .password("ignored")
                .authorities(List.of())
                .build();

        String token = jwtService.generateToken("alice@example.com");

        assertThat(jwtService.isTokenValid(token, otherUser)).isFalse();
    }

    @Test
    void constructorFailsFastOnMissingOrShortSecret() {
        assertThatThrownBy(() -> new JwtService("", ONE_HOUR_MS))
                .isInstanceOf(IllegalStateException.class);

        String shortSecret = Base64.getEncoder().encodeToString("too-short".getBytes());
        assertThatThrownBy(() -> new JwtService(shortSecret, ONE_HOUR_MS))
                .isInstanceOf(IllegalStateException.class);

        assertThatThrownBy(() -> new JwtService("not-valid-base64!!!", ONE_HOUR_MS))
                .isInstanceOf(IllegalStateException.class);
    }
}
