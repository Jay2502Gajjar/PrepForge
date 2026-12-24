package com.prepforge.dto;

import java.time.Instant;
import java.util.Map;

/**
 * Standardized JSON error payload returned by {@code GlobalExceptionHandler}.
 */
public record ApiErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        Map<String, String> fieldErrors
) {
}
