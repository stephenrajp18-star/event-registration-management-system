package com.eventregistration.exception;

/**
 * Thrown when an authenticated user attempts an action outside their role or resource ownership.
 */
public class ForbiddenOperationException extends RuntimeException {

    public ForbiddenOperationException(String message) {
        super(message);
    }
}
