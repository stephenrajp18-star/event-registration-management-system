package com.eventregistration.exception;

/**
 * Thrown when a requested entity (user, event, or registration) cannot be found.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
