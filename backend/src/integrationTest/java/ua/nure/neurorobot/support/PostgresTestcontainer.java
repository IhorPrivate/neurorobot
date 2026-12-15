package ua.nure.neurorobot.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * The only database of the tests: PostgreSQL of the production major version in a container. Imported by every
 * integration test (through {@link AbstractIT}) and by {@code @DataJpaTest} slices, so that Spring's context cache
 * starts one container per JVM. Flyway runs the real migrations in it.
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresTestcontainer {

    /** Image of the container; the same major version as production. */
    public static final String IMAGE = "postgres:18-alpine";

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer(IMAGE);
    }
}
