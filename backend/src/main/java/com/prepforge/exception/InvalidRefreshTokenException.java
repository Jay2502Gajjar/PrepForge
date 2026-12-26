package com.prepforge.exception;

/**
 * Thrown when a refresh token is missing, unknown, expired, revoked, or reused.
 */
public class InvalidRefreshTokenException extends RuntimeException {

    public InvalidRefreshTokenException(String message) {
        super(message);
    }
}
