package com.prepforge.service;

import com.prepforge.dto.HealthResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Service responsible for checking application and database connectivity.
 */
@Service
public class HealthService {

    private static final String HEALTH_QUERY = "SELECT 1";

    private final JdbcTemplate jdbcTemplate;

    public HealthService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Verifies Neon PostgreSQL connectivity by executing {@code SELECT 1}.
     *
     * @return a {@link HealthResponse} with {@code UP} when reachable, or {@code DOWN} otherwise
     */
    public HealthResponse checkHealth() {
        try {
            Integer result = jdbcTemplate.queryForObject(HEALTH_QUERY, Integer.class);
            if (Integer.valueOf(1).equals(result)) {
                return new HealthResponse("UP", "UP");
            }
        } catch (Exception ex) {
            // Swallow internal exception details so they are never exposed to callers
        }
        return new HealthResponse("DOWN", "DOWN");
    }
}
