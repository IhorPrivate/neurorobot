package ua.nure.neurorobot.infra.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * Enables {@code @Scheduled} methods. The scheduler bean is named {@code taskScheduler} on purpose: the WebSocket
 * broker registers schedulers of its own, and scheduled methods pick the bean with this name.
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {

    /**
     * Scheduler of maintenance jobs (purge of expired sessions and jobs features add).
     *
     * @return a small platform-thread scheduler
     */
    @Bean(name = "taskScheduler")
    ThreadPoolTaskScheduler taskScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(2);
        scheduler.setThreadNamePrefix("nr-scheduler-");
        return scheduler;
    }
}
