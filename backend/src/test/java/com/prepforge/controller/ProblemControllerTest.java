package com.prepforge.controller;

import com.prepforge.config.SecurityConfig;
import com.prepforge.dto.CreateProblemRequest;
import com.prepforge.dto.PagedResponse;
import com.prepforge.dto.ProblemResponse;
import com.prepforge.dto.ProblemSearchResultResponse;
import com.prepforge.dto.UpdateProblemRequest;
import com.prepforge.dto.UpdateProblemStatusRequest;
import com.prepforge.entity.Difficulty;
import com.prepforge.entity.ProblemStatus;
import com.prepforge.exception.DuplicateResourceException;
import com.prepforge.exception.ResourceNotFoundException;
import com.prepforge.security.JwtService;
import com.prepforge.security.RestAccessDeniedHandler;
import com.prepforge.security.RestAuthenticationEntryPoint;
import com.prepforge.service.PatService;
import com.prepforge.service.ProblemSearchService;
import com.prepforge.service.ProblemService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProblemController.class)
@Import({
        SecurityConfig.class,
        JwtService.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
@ActiveProfiles("test")
class ProblemControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private ProblemService problemService;

    @MockitoBean
    private ProblemSearchService problemSearchService;

    @MockitoBean
    private PatService patService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    private String mockAuthenticatedUser() {
        String token = jwtService.generateToken("alice@example.com");
        when(userDetailsService.loadUserByUsername("alice@example.com"))
                .thenReturn(User.withUsername("alice@example.com")
                        .password("hashed")
                        .authorities(List.of())
                        .build());
        return "Bearer " + token;
    }

    private ProblemResponse sampleResponse(Long id, ProblemStatus status, Instant solvedAt) {
        return new ProblemResponse(
                id,
                1,
                "Two Sum",
                "https://leetcode.com/problems/two-sum/",
                Difficulty.EASY,
                status,
                List.of("Array", "Hash Table"),
                "Use a map",
                solvedAt,
                Instant.parse("2026-12-24T17:00:00Z"),
                Instant.parse("2026-12-24T17:00:00Z")
        );
    }

    @Test
    void unauthenticatedRequestsReturn401Json() throws Exception {
        mockMvc.perform(get("/api/problems"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Authentication required"));
    }

    @Test
    void createProblemReturns201Created() throws Exception {
        String bearer = mockAuthenticatedUser();
        when(problemService.createProblem(eq("alice@example.com"), any(CreateProblemRequest.class)))
                .thenReturn(sampleResponse(42L, ProblemStatus.UNSOLVED, null));

        mockMvc.perform(post("/api/problems")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "leetcodeNumber": 1,
                                  "title": "Two Sum",
                                  "url": "https://leetcode.com/problems/two-sum/",
                                  "difficulty": "EASY",
                                  "topics": ["Array", "Hash Table"],
                                  "notes": "Use a map"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.leetcodeNumber").value(1))
                .andExpect(jsonPath("$.title").value("Two Sum"))
                .andExpect(jsonPath("$.difficulty").value("EASY"))
                .andExpect(jsonPath("$.status").value("UNSOLVED"))
                .andExpect(jsonPath("$.topics[0]").value("Array"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.user").doesNotExist());
    }

    @Test
    void listGetUpdatePatchDeleteReturnExpectedStatuses() throws Exception {
        String bearer = mockAuthenticatedUser();
        ProblemResponse unsolved = sampleResponse(42L, ProblemStatus.UNSOLVED, null);
        ProblemResponse solved = sampleResponse(42L, ProblemStatus.SOLVED, Instant.parse("2026-12-24T17:05:00Z"));

        when(problemService.listProblems("alice@example.com", null, Difficulty.EASY, "hash table", "two", 0, 20))
                .thenReturn(new PagedResponse<>(List.of(unsolved), 0, 20, 1L, 1));
        when(problemService.getProblem("alice@example.com", 42L)).thenReturn(unsolved);
        when(problemService.updateProblem(eq("alice@example.com"), eq(42L), any(UpdateProblemRequest.class)))
                .thenReturn(solved);
        when(problemService.updateStatus(eq("alice@example.com"), eq(42L), any(UpdateProblemStatusRequest.class)))
                .thenReturn(solved);
        doNothing().when(problemService).deleteProblem("alice@example.com", 42L);

        mockMvc.perform(get("/api/problems")
                        .header("Authorization", bearer)
                        .param("difficulty", "EASY")
                        .param("topic", "hash table")
                        .param("search", "two"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(42))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.items[0].passwordHash").doesNotExist());

        mockMvc.perform(get("/api/problems/42").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(42));

        mockMvc.perform(put("/api/problems/42")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "leetcodeNumber": 1,
                                  "title": "Two Sum",
                                  "url": "https://leetcode.com/problems/two-sum/",
                                  "difficulty": "EASY",
                                  "status": "SOLVED",
                                  "topics": ["Array", "Hash Table"],
                                  "notes": "Updated"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SOLVED"))
                .andExpect(jsonPath("$.solvedAt").isNotEmpty());

        mockMvc.perform(patch("/api/problems/42/status")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "SOLVED" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SOLVED"));

        mockMvc.perform(delete("/api/problems/42").header("Authorization", bearer))
                .andExpect(status().isNoContent());
    }

    @Test
    void rejectsInvalidUrlSchemeAndInvalidEnumAndBadIdsWith400Json() throws Exception {
        String bearer = mockAuthenticatedUser();

        mockMvc.perform(post("/api/problems")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Bad URL",
                                  "url": "javascript:alert(1)",
                                  "difficulty": "EASY"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.url").exists());

        mockMvc.perform(post("/api/problems")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Bad Enum",
                                  "difficulty": "EXTREME"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Malformed JSON request or invalid field value"));

        mockMvc.perform(get("/api/problems/not-a-number").header("Authorization", bearer))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Invalid value for parameter 'id'"));

        mockMvc.perform(get("/api/problems")
                        .header("Authorization", bearer)
                        .param("difficulty", "INVALID"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Invalid value for parameter 'difficulty'"));
    }

    @Test
    void returns404And409ApiErrorJson() throws Exception {
        String bearer = mockAuthenticatedUser();
        when(problemService.getProblem("alice@example.com", 999L))
                .thenThrow(new ResourceNotFoundException("Problem not found"));
        when(problemService.createProblem(eq("alice@example.com"), any(CreateProblemRequest.class)))
                .thenThrow(new DuplicateResourceException("LeetCode problem #1 already exists"));

        mockMvc.perform(get("/api/problems/999").header("Authorization", bearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Problem not found"));

        mockMvc.perform(post("/api/problems")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "leetcodeNumber": 1,
                                  "title": "Two Sum",
                                  "difficulty": "EASY"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("LeetCode problem #1 already exists"));
    }

    @Test
    void searchReturnsRankedResultsAndRejectsBlankOrMissingQuery() throws Exception {
        String bearer = mockAuthenticatedUser();
        Instant now = Instant.parse("2026-12-26T06:00:00Z");
        when(problemSearchService.search("alice@example.com", "dynamic", 0, 20))
                .thenReturn(new PagedResponse<>(
                        List.of(new ProblemSearchResultResponse(
                                42L, 198, "House Robber", null, Difficulty.MEDIUM,
                                ProblemStatus.SOLVED, List.of("Dynamic Programming"),
                                "DP recurrence", now, now, now, 0.75
                        )),
                        0, 20, 1L, 1
                ));

        mockMvc.perform(get("/api/problems/search")
                        .header("Authorization", bearer)
                        .param("q", "dynamic"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(42))
                .andExpect(jsonPath("$.items[0].rank").value(0.75))
                .andExpect(jsonPath("$.items[0].topics[0]").value("Dynamic Programming"));

        mockMvc.perform(get("/api/problems/search")
                        .header("Authorization", bearer)
                        .param("q", "   "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(get("/api/problems/search")
                        .header("Authorization", bearer))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }
}
