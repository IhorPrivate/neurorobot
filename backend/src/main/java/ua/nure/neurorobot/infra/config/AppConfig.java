package ua.nure.neurorobot.infra.config;

import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Beans every module shares: the typed configuration and the application clock. */
@Configuration
@EnableConfigurationProperties(NeurorobotProperties.class)
public class AppConfig {

    /**
     * The application clock. Services inject it instead of calling {@code Instant.now()}, so that tests control time.
     *
     * @return the system clock in UTC
     */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
