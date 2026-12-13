package com.eventregistration.dto.response;

/**
 * Authentication response containing the signed JWT access token and user metadata.
 */
public record AuthResponse(
        String accessToken,
        String tokenType,
        long expiresInMs,
        UserResponse user
) {
}
