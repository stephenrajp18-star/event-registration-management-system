package com.eventregistration.exception;

/**
 * Thrown when a client request violates business validation rules.
 */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
