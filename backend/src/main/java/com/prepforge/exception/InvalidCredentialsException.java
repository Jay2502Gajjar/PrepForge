package com.prepforge.exception;

/**
 * Thrown when login credentials are invalid (unknown email or wrong password).
 */
public class InvalidCredentialsException extends RuntimeException {

    public static final String DEFAULT_MESSAGE = "Invalid email or password";

    public InvalidCredentialsException() {
        super(DEFAULT_MESSAGE);
    }
}
