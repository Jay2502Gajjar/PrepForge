package com.prepforge.exception;

/**
 * Thrown when a request violates an explicit API contract rule (e.g., invalid {@code Idempotency-Key}).
 */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
