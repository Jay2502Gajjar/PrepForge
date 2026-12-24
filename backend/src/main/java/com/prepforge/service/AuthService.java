package com.prepforge.service;

import com.prepforge.dto.AuthResponse;
import com.prepforge.dto.LoginRequest;
import com.prepforge.dto.RegisterRequest;
import com.prepforge.dto.UserResponse;
import com.prepforge.entity.User;
import com.prepforge.exception.DuplicateResourceException;
import com.prepforge.exception.InvalidCredentialsException;
import com.prepforge.repository.UserRepository;
import com.prepforge.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Service handling user registration, login, and current-user lookup.
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    /**
     * Registers a new user after verifying uniqueness and hashing the raw password with BCrypt.
     *
     * @param request validated registration payload
     * @return public user details without sensitive fields
     */
    @Transactional
    public UserResponse register(RegisterRequest request) {
        String username = request.username().trim();
        String email = normalizeEmail(request.email());

        if (userRepository.existsByEmail(email)) {
            throw new DuplicateResourceException("Email is already registered");
        }
        if (userRepository.existsByUsername(username)) {
            throw new DuplicateResourceException("Username is already taken");
        }

        String passwordHash = passwordEncoder.encode(request.password());
        User savedUser = userRepository.save(new User(username, email, passwordHash));

        return toUserResponse(savedUser);
    }

    /**
     * Authenticates a user using email and raw password, returning a signed JWT and public user profile.
     *
     * @param request validated login payload
     * @return Bearer token payload with user details
     */
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());

        User user = userRepository.findByEmail(email)
                .orElseThrow(InvalidCredentialsException::new);

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }

        String token = jwtService.generateToken(user.getEmail());
        return AuthResponse.bearer(token, jwtService.getExpirationSeconds(), toUserResponse(user));
    }

    /**
     * Loads the public profile for the currently authenticated user.
     *
     * @param email authenticated principal's email
     * @return public user details without sensitive fields
     */
    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(String email) {
        String normalizedEmail = normalizeEmail(email);

        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(InvalidCredentialsException::new);

        return toUserResponse(user);
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static UserResponse toUserResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getCreatedAt()
        );
    }
}
