package com.prepforge.controller;

import com.prepforge.config.SecurityConfig;
import com.prepforge.dto.SyncProblemRequest;
import com.prepforge.exception.BadRequestException;
import com.prepforge.exception.DuplicateResourceException;
import com.prepforge.security.JwtService;
import com.prepforge.security.RestAccessDeniedHandler;
import com.prepforge.security.RestAuthenticationEntryPoint;
import com.prepforge.service.PatService;
import com.prepforge.service.SyncService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SyncController.class)
@Import({
        SecurityConfig.class,
        JwtService.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
@ActiveProfiles("test")
class SyncControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SyncService syncService;

    @MockitoBean
    private PatService patService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    private void mockPat(String raw, List<String> authorities) {
        when(patService.authenticateAndTouch(raw))
                .thenReturn(Optional.of(new PatService.AuthenticatedPat(
                        "alice@example.com",
                        authorities.stream().map(SimpleGrantedAuthority::new).map(a -> (org.springframework.security.core.GrantedAuthority) a).toList()
                )));
    }

    @Test
    void patWithBothScopesCanSyncAndReplaySetsHeader() throws Exception {
        mockPat("pf_pat_full", List.of(PatService.AUTH_PAT, "SCOPE_PROBLEMS_WRITE", "SCOPE_SOLUTIONS_WRITE"));
        String body = """
                {"problem":{"id":1},"solution":{"id":2},"problemAction":"CREATED","solutionAction":"CREATED"}
                """;
        when(syncService.syncProblem(eq("alice@example.com"), eq("key-1"), any(SyncProblemRequest.class)))
                .thenReturn(new SyncService.SyncOutcome(201, body, true));

        mockMvc.perform(post("/api/sync/problems")
                        .header("Authorization", "Bearer pf_pat_full")
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "leetcodeNumber": 1,
                                  "title": "Two Sum",
                                  "difficulty": "EASY",
                                  "solution": {
                                    "title": "Hash Map",
                                    "language": "Java",
                                    "code": "return map;"
                                  }
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("X-Idempotency-Replayed", "true"))
                .andExpect(jsonPath("$.problemAction").value("CREATED"));
    }

    @Test
    void patMissingSolutionsWriteScopeReceives403WhenSolutionIncluded() throws Exception {
        mockPat("pf_pat_prob_only", List.of(PatService.AUTH_PAT, "SCOPE_PROBLEMS_WRITE"));

        mockMvc.perform(post("/api/sync/problems")
                        .header("Authorization", "Bearer pf_pat_prob_only")
                        .header("Idempotency-Key", "key-2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "leetcodeNumber": 1,
                                  "title": "Two Sum",
                                  "difficulty": "EASY",
                                  "solution": {
                                    "title": "Hash Map",
                                    "language": "Java",
                                    "code": "return map;"
                                  }
                                }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void missingIdempotencyKeyReturns400AndMismatchReturns409() throws Exception {
        mockPat("pf_pat_prob_only", List.of(PatService.AUTH_PAT, "SCOPE_PROBLEMS_WRITE"));
        when(syncService.syncProblem(eq("alice@example.com"), eq(null), any(SyncProblemRequest.class)))
                .thenThrow(new BadRequestException("Idempotency-Key header is required"));
        when(syncService.syncProblem(eq("alice@example.com"), eq("dup-key"), any(SyncProblemRequest.class)))
                .thenThrow(new DuplicateResourceException("Idempotency-Key was already used with a different payload"));

        mockMvc.perform(post("/api/sync/problems")
                        .header("Authorization", "Bearer pf_pat_prob_only")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "leetcodeNumber": 1, "title": "Two Sum", "difficulty": "EASY" }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(post("/api/sync/problems")
                        .header("Authorization", "Bearer pf_pat_prob_only")
                        .header("Idempotency-Key", "dup-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "leetcodeNumber": 1, "title": "Two Sum", "difficulty": "EASY" }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }
}
