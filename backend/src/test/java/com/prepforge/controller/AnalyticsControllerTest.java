package com.prepforge.controller;

import com.prepforge.config.SecurityConfig;
import com.prepforge.dto.AnalyticsOverviewResponse;
import com.prepforge.dto.TopicWeaknessResponse;
import com.prepforge.security.JwtService;
import com.prepforge.security.RestAccessDeniedHandler;
import com.prepforge.security.RestAuthenticationEntryPoint;
import com.prepforge.service.AnalyticsService;
import com.prepforge.service.PatService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AnalyticsController.class)
@Import({
        SecurityConfig.class,
        JwtService.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
@ActiveProfiles("test")
class AnalyticsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private AnalyticsService analyticsService;

    @MockitoBean
    private PatService patService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @Test
    void unauthenticatedOverviewReturns401Json() throws Exception {
        mockMvc.perform(get("/api/analytics/overview"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void authenticatedOverviewReturns200Json() throws Exception {
        String token = jwtService.generateToken("alice@example.com");
        when(userDetailsService.loadUserByUsername("alice@example.com"))
                .thenReturn(User.withUsername("alice@example.com")
                        .password("hashed")
                        .authorities(List.of())
                        .build());
        when(analyticsService.getOverview("alice@example.com"))
                .thenReturn(new AnalyticsOverviewResponse(
                        4, 2, 1, 1, 1, 3, 6, 83.33,
                        List.of(new TopicWeaknessResponse("Graph", 1, 2, 2.0, 1))
                ));

        mockMvc.perform(get("/api/analytics/overview")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalProblems").value(4))
                .andExpect(jsonPath("$.currentStreakDays").value(3))
                .andExpect(jsonPath("$.retentionRate30Days").value(83.33))
                .andExpect(jsonPath("$.weakestTopics[0].topic").value("Graph"));
    }
}
