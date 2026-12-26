package com.prepforge.support;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Shared base class for integration tests backed by an ephemeral PostgreSQL Testcontainer.
 * Uses a {@code @TestConfiguration} {@code @ServiceConnection} bean so Spring's context cache
 * owns the container lifecycle and shares a single running instance across test classes.
 *
 * <p>Flyway runs {@code V1__init_schema.sql} from scratch and Hibernate validates the schema
 * with {@code ddl-auto=validate}, with zero dependency on {@code backend/.env} or Neon.
 *
 * <p>When Docker is unavailable locally, {@code disabledWithoutDocker = true} skips container tests
 * cleanly instead of failing or falling back to a remote database.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresIntegrationTest.PostgresContainerConfig.class)
@Testcontainers(disabledWithoutDocker = true)
public abstract class PostgresIntegrationTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class PostgresContainerConfig {

        @Bean
        @ServiceConnection
        PostgreSQLContainer postgresContainer() {
            return new PostgreSQLContainer("postgres:17-alpine");
        }
    }
}
