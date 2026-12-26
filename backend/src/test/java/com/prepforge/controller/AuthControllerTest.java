package com.prepforge.controller;

import com.prepforge.config.SecurityConfig;
import com.prepforge.dto.AuthResponse;
import com.prepforge.dto.LoginRequest;
import com.prepforge.dto.RegisterRequest;
import com.prepforge.dto.UserResponse;
import com.prepforge.exception.DuplicateResourceException;
import com.prepforge.exception.InvalidCredentialsException;
import com.prepforge.security.JwtService;
import com.prepforge.security.RestAccessDeniedHandler;
import com.prepforge.security.RestAuthenticationEntryPoint;
import com.prepforge.service.AuthService;
import com.prepforge.service.PatService;
import com.prepforge.service.RefreshTokenService;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@Import({
        SecurityConfig.class,
        JwtService.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
@ActiveProfiles("test")
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private RefreshTokenService refreshTokenService;

    @MockitoBean
    private PatService patService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @Test
    void registerReturns201CreatedForValidRequest() throws Exception {
        UserResponse userResponse = new UserResponse(
                1L,
                "alice",
                "alice@example.com",
                Instant.parse("2026-12-17T09:00:00Z")
        );
        when(authService.register(any(RegisterRequest.class))).thenReturn(userResponse);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "alice",
                                  "email": "alice@example.com",
                                  "password": "StrongPass123"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.username").value("alice"))
                .andExpect(jsonPath("$.email").value("alice@example.com"))
                .andExpect(jsonPath("$.createdAt").value("2026-12-17T09:00:00Z"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void registerReturns400BadRequestForInvalidInput() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "al",
                                  "email": "not-an-email",
                                  "password": "short"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.username").exists())
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    void registerReturns409ConflictWhenDuplicateExists() throws Exception {
        when(authService.register(any(RegisterRequest.class)))
                .thenThrow(new DuplicateResourceException("Email is already registered"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "alice",
                                  "email": "alice@example.com",
                                  "password": "StrongPass123"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Email is already registered"));
    }

    @Test
    void loginReturns200OkWithTokenAndUser() throws Exception {
        UserResponse userResponse = new UserResponse(
                1L,
                "alice",
                "alice@example.com",
                Instant.parse("2026-12-17T09:00:00Z")
        );
        AuthResponse authResponse = AuthResponse.bearer("signed.jwt.token", 86400L, userResponse);
        when(authService.login(any(LoginRequest.class))).thenReturn(authResponse);
        when(refreshTokenService.issueForUserId(1L)).thenReturn("raw-refresh-token");
        when(refreshTokenService.buildRefreshCookie("raw-refresh-token"))
                .thenReturn(org.springframework.http.ResponseCookie.from("pf_refresh", "raw-refresh-token")
                        .httpOnly(true).sameSite("Lax").path("/api/auth").build());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "alice@example.com",
                                  "password": "StrongPass123"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("signed.jwt.token"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(86400))
                .andExpect(jsonPath("$.user.id").value(1))
                .andExpect(jsonPath("$.user.username").value("alice"))
                .andExpect(jsonPath("$.user.email").value("alice@example.com"))
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist());
    }

    @Test
    void loginReturns400BadRequestForInvalidInput() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "not-an-email",
                                  "password": ""
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    void loginReturns401UnauthorizedWithGenericMessage() throws Exception {
        when(authService.login(any(LoginRequest.class)))
                .thenThrow(new InvalidCredentialsException());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "alice@example.com",
                                  "password": "WrongPassword"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Invalid email or password"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void meReturns401JsonWhenNoAuthorizationHeader() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Authentication required"));
    }

    @Test
    void meReturns401JsonWhenTokenIsMalformedOrInvalid() throws Exception {
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer not-a-valid.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Authentication required"));
    }

    @Test
    void meReturns200OkWithUserResponseForValidBearerToken() throws Exception {
        String validToken = jwtService.generateToken("alice@example.com");
        when(userDetailsService.loadUserByUsername("alice@example.com"))
                .thenReturn(User.withUsername("alice@example.com")
                        .password("hashed")
                        .authorities(List.of())
                        .build());
        when(authService.getCurrentUser("alice@example.com"))
                .thenReturn(new UserResponse(
                        1L,
                        "alice",
                        "alice@example.com",
                        Instant.parse("2026-12-17T09:00:00Z")
                ));

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + validToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.username").value("alice"))
                .andExpect(jsonPath("$.email").value("alice@example.com"))
                .andExpect(jsonPath("$.createdAt").value("2026-12-17T09:00:00Z"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void loginTrimsEmailWhitespaceAndReturns200OkWithoutTrimmingPassword() throws Exception {
        UserResponse userResponse = new UserResponse(
                1L,
                "alice",
                "alice@example.com",
                Instant.parse("2026-12-17T09:00:00Z")
        );
        AuthResponse authResponse = AuthResponse.bearer("signed.jwt.token", 86400L, userResponse);
        when(authService.login(eq(new LoginRequest("ALICE@example.com", "  StrongPass123  "))))
                .thenReturn(authResponse);
        when(refreshTokenService.issueForUserId(1L)).thenReturn("raw-refresh-token");
        when(refreshTokenService.buildRefreshCookie("raw-refresh-token"))
                .thenReturn(org.springframework.http.ResponseCookie.from("pf_refresh", "raw-refresh-token")
                        .httpOnly(true).sameSite("Lax").path("/api/auth").build());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "  ALICE@example.com  ",
                                  "password": "  StrongPass123  "
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("signed.jwt.token"))
                .andExpect(jsonPath("$.user.email").value("alice@example.com"))
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist());

        verify(authService).login(new LoginRequest("ALICE@example.com", "  StrongPass123  "));
    }

    @Test
    void loginReturns400BadRequestForWhitespaceOnlyEmail() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "   ",
                                  "password": "StrongPass123"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.email").exists());
    }

    @Test
    void registerTrimsEmailAndUsernameWhitespaceAndReturns201CreatedWithoutTrimmingPassword() throws Exception {
        UserResponse userResponse = new UserResponse(
                1L,
                "alice",
                "alice@example.com",
                Instant.parse("2026-12-17T09:00:00Z")
        );
        when(authService.register(eq(new RegisterRequest("alice", "Alice@Example.com", "  StrongPass123  "))))
                .thenReturn(userResponse);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "  alice  ",
                                  "email": "  Alice@Example.com  ",
                                  "password": "  StrongPass123  "
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.username").value("alice"))
                .andExpect(jsonPath("$.email").value("alice@example.com"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        verify(authService).register(new RegisterRequest("alice", "Alice@Example.com", "  StrongPass123  "));
    }

    @Test
    void loginSetsHttpOnlyRefreshCookieAndRefreshRotatesAndLogoutClears() throws Exception {
        UserResponse userResponse = new UserResponse(
                1L, "alice", "alice@example.com", Instant.parse("2026-12-26T06:00:00Z")
        );
        AuthResponse authResponse = AuthResponse.bearer("new.jwt.token", 900L, userResponse);

        when(authService.login(any(LoginRequest.class))).thenReturn(authResponse);
        when(refreshTokenService.issueForUserId(1L)).thenReturn("raw-refresh-1");
        when(refreshTokenService.buildRefreshCookie("raw-refresh-1"))
                .thenReturn(org.springframework.http.ResponseCookie.from("pf_refresh", "raw-refresh-1")
                        .httpOnly(true).sameSite("Lax").path("/api/auth").build());
        when(refreshTokenService.rotate("raw-refresh-1"))
                .thenReturn(new RefreshTokenService.RotationResult(authResponse, "raw-refresh-2"));
        when(refreshTokenService.buildRefreshCookie("raw-refresh-2"))
                .thenReturn(org.springframework.http.ResponseCookie.from("pf_refresh", "raw-refresh-2")
                        .httpOnly(true).sameSite("Lax").path("/api/auth").build());
        when(refreshTokenService.buildClearCookie())
                .thenReturn(org.springframework.http.ResponseCookie.from("pf_refresh", "")
                        .httpOnly(true).sameSite("Lax").path("/api/auth").maxAge(0).build());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "email": "alice@example.com", "password": "StrongPass123" }
                                """))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Set-Cookie", org.hamcrest.Matchers.containsString("HttpOnly")))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Set-Cookie", org.hamcrest.Matchers.containsString("SameSite=Lax")))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Set-Cookie", org.hamcrest.Matchers.containsString("Path=/api/auth")));

        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(new jakarta.servlet.http.Cookie("pf_refresh", "raw-refresh-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("new.jwt.token"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Set-Cookie", org.hamcrest.Matchers.containsString("pf_refresh=raw-refresh-2")));

        mockMvc.perform(post("/api/auth/logout")
                        .cookie(new jakarta.servlet.http.Cookie("pf_refresh", "raw-refresh-2")))
                .andExpect(status().isNoContent())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Set-Cookie", org.hamcrest.Matchers.containsString("Max-Age=0")));

        verify(refreshTokenService).revokeFamilyForToken("raw-refresh-2");
    }

    @Test
    void refreshClearsCookieAndReturns401OnInvalidOrReusedToken() throws Exception {
        when(refreshTokenService.rotate("reused-token"))
                .thenThrow(new com.prepforge.exception.InvalidRefreshTokenException("Refresh token reuse detected; session revoked"));
        when(refreshTokenService.buildClearCookie())
                .thenReturn(org.springframework.http.ResponseCookie.from("pf_refresh", "")
                        .httpOnly(true).sameSite("Lax").path("/api/auth").maxAge(0).build());

        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(new jakarta.servlet.http.Cookie("pf_refresh", "reused-token")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Set-Cookie", org.hamcrest.Matchers.containsString("Max-Age=0")));
    }
}
