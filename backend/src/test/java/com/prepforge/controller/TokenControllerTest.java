package com.prepforge.controller;

import com.prepforge.config.SecurityConfig;
import com.prepforge.dto.CreatePatRequest;
import com.prepforge.dto.CreatePatResponse;
import com.prepforge.dto.PatResponse;
import com.prepforge.entity.TokenScope;
import com.prepforge.security.JwtService;
import com.prepforge.security.RestAccessDeniedHandler;
import com.prepforge.security.RestAuthenticationEntryPoint;
import com.prepforge.service.PatService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TokenController.class)
@Import({
        SecurityConfig.class,
        JwtService.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
@ActiveProfiles("test")
class TokenControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private PatService patService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    private String mockJwt() {
        String token = jwtService.generateToken("alice@example.com");
        when(userDetailsService.loadUserByUsername("alice@example.com"))
                .thenReturn(User.withUsername("alice@example.com")
                        .password("hashed")
                        .authorities(List.of())
                        .build());
        return "Bearer " + token;
    }

    @Test
    void jwtCanCreateListAndRevokeTokensWithoutExposingHashOnGet() throws Exception {
        String bearer = mockJwt();
        Instant now = Instant.parse("2026-12-26T06:00:00Z");
        PatResponse meta = new PatResponse(
                7L, "Chrome Ext", "pf_pat_abcd1234",
                List.of(TokenScope.PROBLEMS_WRITE, TokenScope.SOLUTIONS_WRITE),
                null, now.plusSeconds(86400), null, now
        );

        when(patService.createToken(eq("alice@example.com"), any(CreatePatRequest.class)))
                .thenReturn(new CreatePatResponse("pf_pat_secretRawValue", meta));
        when(patService.listTokens("alice@example.com")).thenReturn(List.of(meta));
        doNothing().when(patService).revokeToken("alice@example.com", 7L);

        mockMvc.perform(post("/api/tokens")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Chrome Ext",
                                  "scopes": ["PROBLEMS_WRITE", "SOLUTIONS_WRITE"],
                                  "expiresInDays": 30
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").value("pf_pat_secretRawValue"))
                .andExpect(jsonPath("$.pat.tokenPrefix").value("pf_pat_abcd1234"));

        mockMvc.perform(get("/api/tokens").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].tokenPrefix").value("pf_pat_abcd1234"))
                .andExpect(jsonPath("$[0].tokenHash").doesNotExist())
                .andExpect(jsonPath("$[0].token").doesNotExist());

        mockMvc.perform(delete("/api/tokens/7").header("Authorization", bearer))
                .andExpect(status().isNoContent());
    }

    @Test
    void patReceives403ForbiddenOnTokenManagementEndpoints() throws Exception {
        when(patService.authenticateAndTouch("pf_pat_validpat"))
                .thenReturn(Optional.of(new PatService.AuthenticatedPat(
                        "alice@example.com",
                        List.of(
                                new SimpleGrantedAuthority(PatService.AUTH_PAT),
                                new SimpleGrantedAuthority("SCOPE_PROBLEMS_WRITE"),
                                new SimpleGrantedAuthority("SCOPE_SOLUTIONS_WRITE")
                        )
                )));

        mockMvc.perform(get("/api/tokens")
                        .header("Authorization", "Bearer pf_pat_validpat"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value("Insufficient permissions"));

        mockMvc.perform(post("/api/tokens")
                        .header("Authorization", "Bearer pf_pat_validpat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "name": "Evil", "scopes": ["PROBLEMS_WRITE"] }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }
}
