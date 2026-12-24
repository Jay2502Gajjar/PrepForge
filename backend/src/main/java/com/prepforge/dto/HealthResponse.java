package com.prepforge.dto;

/**
 * Response payload returned by the {@code GET /api/health} endpoint.
 */
public record HealthResponse(String status, String database) {
}
