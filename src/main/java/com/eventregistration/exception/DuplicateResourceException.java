package com.eventregistration.exception;

/**
 * Thrown when attempting to create a duplicate unique resource (such as email or event registration).
 */
public class DuplicateResourceException extends RuntimeException {

    public DuplicateResourceException(String message) {
        super(message);
    }
}
