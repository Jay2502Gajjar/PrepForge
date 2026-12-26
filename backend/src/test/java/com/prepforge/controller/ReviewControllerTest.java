package com.prepforge.controller;

import com.prepforge.config.SecurityConfig;
import com.prepforge.dto.DueReviewItemResponse;
import com.prepforge.dto.PagedResponse;
import com.prepforge.dto.ReviewLogResponse;
import com.prepforge.dto.ReviewStateResponse;
import com.prepforge.dto.SubmitReviewRequest;
import com.prepforge.entity.Difficulty;
import com.prepforge.entity.ProblemStatus;
import com.prepforge.exception.ResourceNotFoundException;
import com.prepforge.security.JwtService;
import com.prepforge.security.RestAccessDeniedHandler;
import com.prepforge.security.RestAuthenticationEntryPoint;
import com.prepforge.service.PatService;
import com.prepforge.service.ReviewService;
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
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ReviewController.class)
@Import({
        SecurityConfig.class,
        JwtService.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
@ActiveProfiles("test")
class ReviewControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private ReviewService reviewService;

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

    @Test
    void unauthenticatedRequestReturns401Json() throws Exception {
        mockMvc.perform(get("/api/reviews/due"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void dueSubmitAndHistoryReturn200Ok() throws Exception {
        String bearer = mockAuthenticatedUser();
        Instant now = Instant.parse("2026-12-26T06:00:00Z");

        when(reviewService.getDueReviews("alice@example.com", 0, 20))
                .thenReturn(new PagedResponse<>(
                        List.of(new DueReviewItemResponse(
                                100L, 1, "Two Sum", Difficulty.EASY, ProblemStatus.REVISION,
                                0, 1, 2.36, now, now, 2
                        )),
                        0, 20, 1L, 1
                ));

        when(reviewService.submitReview(eq("alice@example.com"), eq(100L), any(SubmitReviewRequest.class)))
                .thenReturn(new ReviewStateResponse(
                        100L, ProblemStatus.SOLVED, 1, 1, 2.6, now.plusSeconds(86400), now, 5
                ));

        when(reviewService.getReviewHistory("alice@example.com", 100L))
                .thenReturn(List.of(new ReviewLogResponse(1L, 100L, 5, 1, 2.6, now)));

        mockMvc.perform(get("/api/reviews/due").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].problemId").value(100))
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(post("/api/reviews/100")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "quality": 5 }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.problemStatus").value("SOLVED"))
                .andExpect(jsonPath("$.intervalDays").value(1));

        mockMvc.perform(get("/api/reviews/100/history").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].quality").value(5));
    }

    @Test
    void rejectsOutOfRangeQualityWith400AndReturns404ForMissing() throws Exception {
        String bearer = mockAuthenticatedUser();

        mockMvc.perform(post("/api/reviews/100")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "quality": 6 }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.quality").exists());

        when(reviewService.submitReview(eq("alice@example.com"), eq(999L), any(SubmitReviewRequest.class)))
                .thenThrow(new ResourceNotFoundException("Problem not found"));

        mockMvc.perform(post("/api/reviews/999")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "quality": 4 }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }
}
