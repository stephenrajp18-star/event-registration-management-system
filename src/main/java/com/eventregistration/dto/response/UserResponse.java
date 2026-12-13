package com.eventregistration.dto.response;

import com.eventregistration.model.Role;

import java.time.Instant;

/**
 * Public user representation exposed in API responses without sensitive credentials.
 */
public record UserResponse(
        String id,
        String name,
        String email,
        Role role,
        Instant createdAt
) {
}
