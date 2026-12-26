package com.prepforge.controller;

import com.prepforge.config.SecurityConfig;
import com.prepforge.dto.CreateSolutionRequest;
import com.prepforge.dto.SolutionResponse;
import com.prepforge.dto.UpdateSolutionRequest;
import com.prepforge.exception.ResourceNotFoundException;
import com.prepforge.security.JwtService;
import com.prepforge.security.RestAccessDeniedHandler;
import com.prepforge.security.RestAuthenticationEntryPoint;
import com.prepforge.service.PatService;
import com.prepforge.service.SolutionService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SolutionController.class)
@Import({
        SecurityConfig.class,
        JwtService.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
@ActiveProfiles("test")
class SolutionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private SolutionService solutionService;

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

    private SolutionResponse sampleResponse() {
        Instant now = Instant.parse("2026-12-26T06:00:00Z");
        return new SolutionResponse(
                501L, 100L, "Hash Map", "Java", "return map;", "One pass", "O(n)", "O(n)", now, now
        );
    }

    @Test
    void unauthenticatedRequestReturns401Json() throws Exception {
        mockMvc.perform(get("/api/problems/100/solutions"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void crudEndpointsReturnExpectedStatuses() throws Exception {
        String bearer = mockAuthenticatedUser();
        SolutionResponse resp = sampleResponse();

        when(solutionService.createSolution(eq("alice@example.com"), eq(100L), any(CreateSolutionRequest.class)))
                .thenReturn(resp);
        when(solutionService.listSolutions("alice@example.com", 100L)).thenReturn(List.of(resp));
        when(solutionService.updateSolution(eq("alice@example.com"), eq(100L), eq(501L), any(UpdateSolutionRequest.class)))
                .thenReturn(resp);
        doNothing().when(solutionService).deleteSolution("alice@example.com", 100L, 501L);

        mockMvc.perform(post("/api/problems/100/solutions")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Hash Map",
                                  "language": "Java",
                                  "code": "return map;",
                                  "explanation": "One pass",
                                  "timeComplexity": "O(n)",
                                  "spaceComplexity": "O(n)"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(501))
                .andExpect(jsonPath("$.problemId").value(100));

        mockMvc.perform(get("/api/problems/100/solutions").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Hash Map"));

        mockMvc.perform(put("/api/problems/100/solutions/501")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Hash Map",
                                  "language": "Java",
                                  "code": "return map;"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(501));

        mockMvc.perform(delete("/api/problems/100/solutions/501").header("Authorization", bearer))
                .andExpect(status().isNoContent());
    }

    @Test
    void rejectsBlankCodeWith400AndReturns404ForMissing() throws Exception {
        String bearer = mockAuthenticatedUser();

        mockMvc.perform(post("/api/problems/100/solutions")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Empty",
                                  "language": "Java",
                                  "code": "   "
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.code").exists());

        when(solutionService.listSolutions("alice@example.com", 999L))
                .thenThrow(new ResourceNotFoundException("Problem not found"));

        mockMvc.perform(get("/api/problems/999/solutions").header("Authorization", bearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }
}
