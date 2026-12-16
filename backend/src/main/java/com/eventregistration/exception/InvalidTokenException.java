package com.eventregistration.exception;

/**
 * Thrown when a JWT token is malformed, expired, or has an invalid signature.
 */
public class InvalidTokenException extends RuntimeException {

    public InvalidTokenException(String message) {
        super(message);
    }
}
