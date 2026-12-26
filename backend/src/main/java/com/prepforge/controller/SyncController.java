package com.prepforge.controller;

import com.prepforge.dto.SyncProblemRequest;
import com.prepforge.service.PatService;
import com.prepforge.service.SyncService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for idempotent Chrome extension problem and solution synchronization.
 */
@RestController
@RequestMapping("/api/sync")
public class SyncController {

    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
    public static final String REPLAYED_HEADER = "X-Idempotency-Replayed";

    private final SyncService syncService;

    public SyncController(SyncService syncService) {
        this.syncService = syncService;
    }

    @PostMapping("/problems")
    public ResponseEntity<String> syncProblem(
            Authentication authentication,
            @RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String idempotencyKey,
            @Valid @RequestBody SyncProblemRequest request
    ) {
        if (request.solution() != null && isPatWithoutAuthority(authentication, "SCOPE_SOLUTIONS_WRITE")) {
            throw new AccessDeniedException("PAT lacks required scope: SOLUTIONS_WRITE");
        }

        SyncService.SyncOutcome outcome = syncService.syncProblem(
                authentication.getName(), idempotencyKey, request
        );

        ResponseEntity.BodyBuilder builder = ResponseEntity.status(outcome.status())
                .contentType(MediaType.APPLICATION_JSON);
        if (outcome.replayed()) {
            builder.header(REPLAYED_HEADER, "true");
        }
        return builder.body(outcome.bodyJson());
    }

    private static boolean isPatWithoutAuthority(Authentication authentication, String requiredAuthority) {
        boolean isPat = authentication.getAuthorities().stream()
                .anyMatch(a -> PatService.AUTH_PAT.equals(a.getAuthority()));
        if (!isPat) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .noneMatch(a -> requiredAuthority.equals(a.getAuthority()));
    }
}
