package com.prepforge.service;

import com.prepforge.dto.CreatePatRequest;
import com.prepforge.dto.CreatePatResponse;
import com.prepforge.dto.PatResponse;
import com.prepforge.entity.PersonalAccessToken;
import com.prepforge.entity.TokenScope;
import com.prepforge.entity.User;
import com.prepforge.exception.InvalidCredentialsException;
import com.prepforge.exception.ResourceNotFoundException;
import com.prepforge.repository.PersonalAccessTokenRepository;
import com.prepforge.repository.UserRepository;
import com.prepforge.security.TokenHashing;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Manages scoped, revocable Personal Access Tokens (PATs) prefixed with {@code pf_pat_}.
 */
@Service
public class PatService {

    public static final String PAT_PREFIX = "pf_pat_";
    public static final String AUTH_PAT = "AUTH_PAT";
    public static final String AUTH_JWT = "AUTH_JWT";
    private static final int TOKEN_BYTES = 32;
    private static final int DISPLAY_PREFIX_LEN = 15; // e.g., "pf_pat_" + 8 chars

    private final PersonalAccessTokenRepository patRepository;
    private final UserRepository userRepository;

    public PatService(PersonalAccessTokenRepository patRepository, UserRepository userRepository) {
        this.patRepository = patRepository;
        this.userRepository = userRepository;
    }

    public record AuthenticatedPat(String userEmail, List<GrantedAuthority> authorities) {
    }

    @Transactional
    public CreatePatResponse createToken(String userEmail, CreatePatRequest request) {
        User user = resolveUser(userEmail);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

        String rawToken = PAT_PREFIX + TokenHashing.generateOpaqueToken(TOKEN_BYTES);
        String displayPrefix = rawToken.substring(0, Math.min(DISPLAY_PREFIX_LEN, rawToken.length()));
        String tokenHash = TokenHashing.sha256Hex(rawToken);

        Set<TokenScope> uniqueScopes = new LinkedHashSet<>(request.scopes());
        String serializedScopes = uniqueScopes.stream()
                .map(Enum::name)
                .collect(Collectors.joining(","));

        Instant expiresAt = request.expiresInDays() != null
                ? now.plus(request.expiresInDays(), ChronoUnit.DAYS)
                : null;

        PersonalAccessToken saved = patRepository.save(new PersonalAccessToken(
                user, request.name(), displayPrefix, tokenHash, serializedScopes, expiresAt, now
        ));
        return new CreatePatResponse(rawToken, toResponse(saved));
    }

    @Transactional(readOnly = true)
    public List<PatResponse> listTokens(String userEmail) {
        User user = resolveUser(userEmail);
        return patRepository.findByUserIdOrderByCreatedAtDescIdDesc(user.getId())
                .stream()
                .map(PatService::toResponse)
                .toList();
    }

    @Transactional
    public void revokeToken(String userEmail, Long tokenId) {
        User user = resolveUser(userEmail);
        PersonalAccessToken token = patRepository.findByIdAndUserId(tokenId, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Token not found"));
        token.revoke(Instant.now().truncatedTo(ChronoUnit.MICROS));
        patRepository.save(token);
    }

    /**
     * Authenticates a raw {@code pf_pat_...} token via SHA-256 hash lookup and updates {@code last_used_at}.
     */
    @Transactional
    public Optional<AuthenticatedPat> authenticateAndTouch(String rawToken) {
        if (rawToken == null || !rawToken.startsWith(PAT_PREFIX)) {
            return Optional.empty();
        }
        String hash = TokenHashing.sha256Hex(rawToken);
        Optional<PersonalAccessToken> opt = patRepository.findByTokenHash(hash);
        if (opt.isEmpty()) {
            return Optional.empty();
        }

        PersonalAccessToken pat = opt.get();
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        if (pat.isRevoked() || pat.isExpired(now)) {
            return Optional.empty();
        }

        pat.markUsed(now);
        patRepository.save(pat);

        List<GrantedAuthority> authorities = new ArrayList<>();
        authorities.add(new SimpleGrantedAuthority(AUTH_PAT));
        for (TokenScope scope : parseScopes(pat.getScopes())) {
            authorities.add(new SimpleGrantedAuthority("SCOPE_" + scope.name()));
        }
        return Optional.of(new AuthenticatedPat(pat.getUser().getEmail(), authorities));
    }

    private User resolveUser(String email) {
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        return userRepository.findByEmail(normalizedEmail)
                .orElseThrow(InvalidCredentialsException::new);
    }

    private static List<TokenScope> parseScopes(String serialized) {
        if (serialized == null || serialized.isBlank()) {
            return List.of();
        }
        return Arrays.stream(serialized.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(TokenScope::valueOf)
                .toList();
    }

    private static PatResponse toResponse(PersonalAccessToken pat) {
        return new PatResponse(
                pat.getId(),
                pat.getName(),
                pat.getTokenPrefix(),
                parseScopes(pat.getScopes()),
                pat.getLastUsedAt(),
                pat.getExpiresAt(),
                pat.getRevokedAt(),
                pat.getCreatedAt()
        );
    }
}
