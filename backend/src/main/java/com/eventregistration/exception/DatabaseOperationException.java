package com.eventregistration.exception;

/**
 * Thrown when a database persistence or connectivity operation fails.
 */
public class DatabaseOperationException extends RuntimeException {

    public DatabaseOperationException(String message, Throwable cause) {
        super(message, cause);
    }
}
