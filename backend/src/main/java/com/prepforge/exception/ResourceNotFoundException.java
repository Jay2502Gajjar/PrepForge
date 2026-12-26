package com.prepforge.exception;

/**
 * Thrown when a requested resource does not exist or is not owned by the authenticated user.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
