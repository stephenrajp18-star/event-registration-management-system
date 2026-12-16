package com.eventregistration.exception;

/**
 * Thrown when an operation conflicts with the current resource state (e.g., full event or active registrations).
 */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
