package com.prepforge.controller;

import com.prepforge.dto.CreatePatRequest;
import com.prepforge.dto.CreatePatResponse;
import com.prepforge.dto.PatResponse;
import com.prepforge.service.PatService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * JWT-only REST controller for managing Personal Access Tokens (PATs).
 */
@RestController
@RequestMapping("/api/tokens")
public class TokenController {

    private final PatService patService;

    public TokenController(PatService patService) {
        this.patService = patService;
    }

    @PostMapping
    public ResponseEntity<CreatePatResponse> createToken(
            Authentication authentication,
            @Valid @RequestBody CreatePatRequest request
    ) {
        CreatePatResponse response = patService.createToken(authentication.getName(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<List<PatResponse>> listTokens(Authentication authentication) {
        return ResponseEntity.ok(patService.listTokens(authentication.getName()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> revokeToken(
            Authentication authentication,
            @PathVariable Long id
    ) {
        patService.revokeToken(authentication.getName(), id);
        return ResponseEntity.noContent().build();
    }
}
