package com.prepforge.config;

import com.prepforge.security.AuthRateLimitFilter;
import com.prepforge.security.JwtAuthenticationFilter;
import com.prepforge.security.JwtService;
import com.prepforge.security.RestAccessDeniedHandler;
import com.prepforge.security.RestAuthenticationEntryPoint;
import com.prepforge.service.PatService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import tools.jackson.databind.ObjectMapper;

/**
 * Configures stateless JWT/PAT authentication, auth rate limiting, and password hashing.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtService jwtService,
            UserDetailsService userDetailsService,
            PatService patService,
            RestAuthenticationEntryPoint authenticationEntryPoint,
            RestAccessDeniedHandler accessDeniedHandler,
            ObjectMapper objectMapper,
            @Value("${app.rate-limit.enabled:true}") boolean rateLimitEnabled,
            @Value("${app.rate-limit.max-requests:10}") int rateLimitMaxRequests,
            @Value("${app.rate-limit.window-seconds:60}") long rateLimitWindowSeconds
    ) throws Exception {
        JwtAuthenticationFilter jwtAuthenticationFilter =
                new JwtAuthenticationFilter(jwtService, userDetailsService, patService);
        AuthRateLimitFilter rateLimitFilter =
                new AuthRateLimitFilter(rateLimitEnabled, rateLimitMaxRequests, rateLimitWindowSeconds, objectMapper);

        return http
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler)
                )
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/api/health").permitAll()
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/auth/register",
                                "/api/auth/login",
                                "/api/auth/refresh",
                                "/api/auth/logout"
                        ).permitAll()
                        .requestMatchers("/api/auth/me", "/api/tokens/**", "/api/analytics/**", "/api/reviews/**")
                        .hasAuthority(PatService.AUTH_JWT)
                        .requestMatchers(HttpMethod.GET, "/api/problems/**")
                        .hasAnyAuthority(PatService.AUTH_JWT, "SCOPE_PROBLEMS_READ")
                        .requestMatchers("/api/problems/*/solutions/**")
                        .hasAnyAuthority(PatService.AUTH_JWT, "SCOPE_SOLUTIONS_WRITE")
                        .requestMatchers("/api/problems/**")
                        .hasAnyAuthority(PatService.AUTH_JWT, "SCOPE_PROBLEMS_WRITE")
                        .requestMatchers(HttpMethod.POST, "/api/sync/**")
                        .hasAnyAuthority(PatService.AUTH_JWT, "SCOPE_PROBLEMS_WRITE")
                        .anyRequest().authenticated()
                )
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(rateLimitFilter, JwtAuthenticationFilter.class)
                .build();
    }
}
