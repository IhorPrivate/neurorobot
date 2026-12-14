package ua.nure.neurorobot.training.config;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration {@code neurorobot.training.*}: size and timing of the training worker pool.
 *
 * @param workers             platform threads that run jobs; the pool uses {@code max(1, min(workers, cores))}
 * @param idlePollMs          how long the dispatcher waits for a wake-up before it looks at the queue again
 * @param progressMinIntervalMs minimum time between two {@code training.progress} events of one job; 0 disables the throttle
 * @param shutdownWaitMs      how long the application waits for running jobs to write their stop checkpoint
 */
@Validated
@ConfigurationProperties("neurorobot.training")
public record TrainingProperties(
        @Min(1) @DefaultValue("2") int workers,
        @Min(10) @DefaultValue("1000") long idlePollMs,
        @Min(0) @DefaultValue("250") long progressMinIntervalMs,
        @Min(0) @DefaultValue("5000") long shutdownWaitMs) {
}
