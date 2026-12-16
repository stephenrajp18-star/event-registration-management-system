package com.eventregistration.unit;

import com.eventregistration.dto.request.LoginRequest;
import com.eventregistration.dto.request.RegisterRequest;
import com.eventregistration.dto.response.AuthResponse;
import com.eventregistration.exception.DuplicateResourceException;
import com.eventregistration.exception.ForbiddenOperationException;
import com.eventregistration.exception.InvalidCredentialsException;
import com.eventregistration.model.Role;
import com.eventregistration.model.User;
import com.eventregistration.repository.UserRepository;
import com.eventregistration.security.JwtService;
import com.eventregistration.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link AuthService}.
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String SECRET = Base64.getEncoder().encodeToString(
            "0123456789abcdef0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8)
    );
    private static final String INVITE_CODE = "org-secret-123";

    @Mock
    private UserRepository userRepository;

    @Mock
    private AuthenticationManager authenticationManager;

    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        jwtService = new JwtService(SECRET, 3600000L);
        authService = new AuthService(userRepository, passwordEncoder, jwtService, authenticationManager, INVITE_CODE);
    }

    @Test
    void registersUserWithBcryptHashedPasswordAndReturnsJwt() {
        RegisterRequest request = new RegisterRequest();
        request.setName("Jane Doe");
        request.setEmail("Jane@Example.com");
        request.setPassword("Password123!");
        request.setConfirmPassword("Password123!");

        when(userRepository.existsByEmail("jane@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId("u-100");
            assertNotEquals("Password123!", u.getPassword());
            assertTrue(passwordEncoder.matches("Password123!", u.getPassword()));
            return u;
        });

        AuthResponse response = authService.register(request, null);
        assertEquals("Bearer", response.tokenType());
        assertEquals(Role.USER, response.user().role());
        assertEquals("jane@example.com", response.user().email());
        assertNotNull(response.accessToken());
    }

    @Test
    void rejectsDuplicateEmailRegistration() {
        RegisterRequest request = new RegisterRequest();
        request.setName("Jane Doe");
        request.setEmail("jane@example.com");
        request.setPassword("Password123!");
        request.setConfirmPassword("Password123!");

        when(userRepository.existsByEmail("jane@example.com")).thenReturn(true);
        assertThrows(DuplicateResourceException.class, () -> authService.register(request, null));
    }

    @Test
    void rejectsOrganizerRegistrationWithoutValidInviteSecret() {
        RegisterRequest request = new RegisterRequest();
        request.setName("Org User");
        request.setEmail("org@example.com");
        request.setPassword("Password123!");
        request.setConfirmPassword("Password123!");
        request.setRole(Role.ORGANIZER);

        assertThrows(ForbiddenOperationException.class, () -> authService.register(request, "wrong-code"));
    }

    @Test
    void allowsOrganizerRegistrationWithValidSecretHeader() {
        RegisterRequest request = new RegisterRequest();
        request.setName("Org User");
        request.setEmail("org@example.com");
        request.setPassword("Password123!");
        request.setConfirmPassword("Password123!");
        request.setRole(Role.ORGANIZER);

        when(userRepository.existsByEmail("org@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId("org-1");
            return u;
        });

        AuthResponse response = authService.register(request, INVITE_CODE);
        assertEquals(Role.ORGANIZER, response.user().role());
    }

    @Test
    void logsInValidUserAndRejectsInvalidPassword() {
        User user = new User("Jane", "jane@example.com", passwordEncoder.encode("Password123!"), Role.USER);
        user.setId("u-100");
        LoginRequest login = new LoginRequest();
        login.setEmail("jane@example.com");
        login.setPassword("Password123!");

        when(userRepository.findByEmail("jane@example.com")).thenReturn(Optional.of(user));
        AuthResponse ok = authService.login(login);
        assertEquals("jane@example.com", ok.user().email());

        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("Bad credentials"));
        assertThrows(InvalidCredentialsException.class, () -> authService.login(login));
    }
}
