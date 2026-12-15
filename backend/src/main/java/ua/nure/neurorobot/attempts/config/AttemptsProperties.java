package ua.nure.neurorobot.attempts.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Settings of the attempt ticker (prefix {@code neurorobot.attempts}).
 *
 * @param tickerThreads   platform threads of the tick scheduler; each uses at most one database connection at a time
 * @param maxTickFailures consecutive failed ticks of one run after which the run is parked (it stays RUNNING)
 */
@Validated
@ConfigurationProperties("neurorobot.attempts")
public record AttemptsProperties(
        @Min(1) @Max(8) @DefaultValue("2") int tickerThreads,
        @Min(1) @Max(20) @DefaultValue("3") int maxTickFailures) {
}
