package ua.nure.neurorobot.scores.service;

import java.time.Clock;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.transaction.PlatformTransactionManager;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;
import ua.nure.neurorobot.sessions.service.SessionLeaderboardStore;
import ua.nure.neurorobot.sessions.service.SessionQuery;

/**
 * For integration tests that mock the session port: a leaderboard publisher that schedules no debounced flush. The real
 * one flushes 500 ms after a join or a start on the scheduler thread and reads {@code SessionQuery.state} there; on a
 * Mockito mock that call can land between {@code when(...)} and {@code thenReturn(...)} of a later test and break its
 * stubbing ({@code WrongTypeOfReturnValue}). Direct calls ({@code publishNow}, {@code announce}) stay real.
 */
@TestConfiguration(proxyBeanMethods = false)
public class QuietLeaderboardConfig {

    @Bean
    @Primary
    LeaderboardPublisher quietLeaderboardPublisher(@Qualifier("taskScheduler") ThreadPoolTaskScheduler scheduler,
            PlatformTransactionManager transactionManager, SessionQuery sessions, SessionLeaderboardStore store,
            LeaderboardAssembler assembler, RealtimePublisher realtime, ApplicationEventPublisher events, Clock clock) {
        return new LeaderboardPublisher(scheduler, transactionManager, sessions, store, assembler, realtime, events, clock) {
            @Override
            void requestPublication(UUID sessionId) {
                // no flush on the scheduler thread: the session port is a mock shared with the test thread
            }
        };
    }
}
