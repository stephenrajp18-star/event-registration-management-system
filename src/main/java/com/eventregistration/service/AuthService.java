package com.eventregistration.service;

import com.eventregistration.dto.request.LoginRequest;
import com.eventregistration.dto.request.RegisterRequest;
import com.eventregistration.dto.response.AuthResponse;
import com.eventregistration.dto.response.UserResponse;
import com.eventregistration.exception.DuplicateResourceException;
import com.eventregistration.exception.ForbiddenOperationException;
import com.eventregistration.exception.InvalidCredentialsException;
import com.eventregistration.model.Role;
import com.eventregistration.model.User;
import com.eventregistration.repository.UserRepository;
import com.eventregistration.security.JwtService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * Handles user registration, organizer role policy enforcement, BCrypt hashing, and JWT login.
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final String organizerInviteCode;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AuthenticationManager authenticationManager,
            @Value("${app.organizer.invite-code:}") String organizerInviteCode) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.authenticationManager = authenticationManager;
        this.organizerInviteCode = organizerInviteCode;
    }

    /**
     * Registers a new user after validating email uniqueness and organizer role authorization.
     */
    public AuthResponse register(RegisterRequest request, String organizerSecretHeader) {
        Role targetRole = request.getRole() != null ? request.getRole() : Role.USER;
        if (targetRole == Role.ORGANIZER) {
            verifyOrganizerPolicy(organizerSecretHeader, request.getInviteCode());
        }

        String normalizedEmail = normalizeEmail(request.getEmail());
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new DuplicateResourceException("An account with this email already exists");
        }

        User user = new User(
                request.getName().trim(),
                normalizedEmail,
                passwordEncoder.encode(request.getPassword()),
                targetRole
        );

        User saved;
        try {
            saved = userRepository.save(user);
        } catch (DuplicateKeyException ex) {
            throw new DuplicateResourceException("An account with this email already exists");
        }

        return buildAuthResponse(saved);
    }

    /**
     * Authenticates a user by email and password and issues a JWT access token.
     */
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = normalizeEmail(request.getEmail());
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(normalizedEmail, request.getPassword())
            );
        } catch (AuthenticationException ex) {
            throw new InvalidCredentialsException("Invalid email or password");
        }

        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new InvalidCredentialsException("Invalid email or password"));
        return buildAuthResponse(user);
    }

    private void verifyOrganizerPolicy(String headerSecret, String bodyInviteCode) {
        if (organizerInviteCode == null || organizerInviteCode.isBlank()) {
            throw new ForbiddenOperationException("Organizer self-registration is disabled without a valid invite secret");
        }
        String supplied = (headerSecret != null && !headerSecret.isBlank()) ? headerSecret.trim() : bodyInviteCode;
        if (supplied == null || supplied.isBlank() || !constantTimeEquals(organizerInviteCode.trim(), supplied.trim())) {
            throw new ForbiddenOperationException("Organizer registration requires a valid organizer invite secret");
        }
    }

    private boolean constantTimeEquals(String expected, String actual) {
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8)
        );
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private AuthResponse buildAuthResponse(User user) {
        String token = jwtService.generateToken(user);
        UserResponse userResponse = new UserResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.getCreatedAt()
        );
        return new AuthResponse(token, "Bearer", jwtService.getExpirationMs(), userResponse);
    }
}
