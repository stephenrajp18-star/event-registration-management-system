package com.eventregistration.unit;

import com.eventregistration.exception.InvalidTokenException;
import com.eventregistration.model.Role;
import com.eventregistration.model.User;
import com.eventregistration.security.CustomUserDetails;
import com.eventregistration.security.JwtService;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for {@link JwtService} token generation and validation.
 */
class JwtServiceTest {

    private static final String SECRET = Base64.getEncoder().encodeToString(
            "0123456789abcdef0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8)
    );

    @Test
    void generatesAndValidatesJwtToken() {
        JwtService jwtService = new JwtService(SECRET, 3600000L);
        User user = new User("Alice", "alice@example.com", "hashed", Role.USER);
        user.setId("user-1");

        String token = jwtService.generateToken(user);
        assertEquals("alice@example.com", jwtService.extractEmail(token));
        assertTrue(jwtService.isTokenValid(token, new CustomUserDetails(user)));
    }

    @Test
    void rejectsMalformedOrTamperedToken() {
        JwtService jwtService = new JwtService(SECRET, 3600000L);
        assertThrows(InvalidTokenException.class, () -> jwtService.extractEmail("tampered.jwt.token"));
    }

    @Test
    void rejectsExpiredToken() {
        JwtService jwtService = new JwtService(SECRET, -1000L);
        User user = new User("Bob", "bob@example.com", "hashed", Role.USER);
        user.setId("user-2");

        String expiredToken = jwtService.generateToken(user);
        assertThrows(InvalidTokenException.class, () -> jwtService.extractEmail(expiredToken));
    }

    @Test
    void supportsRawUtf8SecretWithHyphens() {
        JwtService jwtService = new JwtService("raw-utf8-secret-with-hyphens-at-least-32-bytes-long", 3600000L);
        User user = new User("Charlie", "charlie@example.com", "hashed", Role.USER);
        user.setId("user-3");

        String token = jwtService.generateToken(user);
        assertEquals("charlie@example.com", jwtService.extractEmail(token));
        assertTrue(jwtService.isTokenValid(token, new CustomUserDetails(user)));
    }
}
