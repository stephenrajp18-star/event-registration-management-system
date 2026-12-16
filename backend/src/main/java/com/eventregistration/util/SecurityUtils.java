package com.eventregistration.util;

import com.eventregistration.exception.ForbiddenOperationException;
import com.eventregistration.security.CustomUserDetails;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Helper utilities for retrieving the currently authenticated user from the security context.
 */
public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static CustomUserDetails getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof CustomUserDetails userDetails)) {
            throw new ForbiddenOperationException("Authenticated user context is unavailable");
        }
        return userDetails;
    }

    public static String getCurrentUserId() {
        return getCurrentUser().getId();
    }
}
