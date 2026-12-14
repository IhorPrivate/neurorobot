package ua.nure.neurorobot.scores.service;

import java.time.Clock;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import ua.nure.neurorobot.events.api.LeaderboardChanged;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.realtime.service.Audience;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;
import ua.nure.neurorobot.scores.dto.LeaderboardView;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.service.SessionLeaderboardStore;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionState;

/**
 * Publishes the live {@code leaderboard.updated}: at most one per session every {@link #WINDOW_MS}, always with the
 * table read at the flush, version plus one per publication. The final table is announced by {@link #announce}.
 */
@Component
class LeaderboardPublisher {

    /** Length of the debounce window in milliseconds (events.md). */
    static final long WINDOW_MS = 500;

    private static final Logger LOG = LoggerFactory.getLogger(LeaderboardPublisher.class);

    private final Set<UUID> pending = ConcurrentHashMap.newKeySet();
    private final ThreadPoolTaskScheduler scheduler;
    private final PlatformTransactionManager transactionManager;
    private final SessionQuery sessions;
    private final SessionLeaderboardStore store;
    private final LeaderboardAssembler assembler;
    private final RealtimePublisher realtime;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    /**
     * @param scheduler          the shared task scheduler
     * @param transactionManager for the flush transaction
     * @param sessions           session state
     * @param store              version counter and final table
     * @param assembler          table builder
     * @param realtime           socket publisher
     * @param events             journal events
     * @param clock              application clock
     */
    LeaderboardPublisher(@Qualifier("taskScheduler") ThreadPoolTaskScheduler scheduler,
            PlatformTransactionManager transactionManager, SessionQuery sessions, SessionLeaderboardStore store,
            LeaderboardAssembler assembler, RealtimePublisher realtime, ApplicationEventPublisher events, Clock clock) {
        this.scheduler = scheduler;
        this.transactionManager = transactionManager;
        this.sessions = sessions;
        this.store = store;
        this.assembler = assembler;
        this.realtime = realtime;
        this.events = events;
        this.clock = clock;
    }

    /**
     * Asks for a publication of the session's table: after the current transaction commits (nothing on rollback),
     * or at once when there is no transaction. The first request of a window schedules the flush.
     *
     * @param sessionId session whose table changed
     */
    void requestPublication(UUID sessionId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    schedule(sessionId);
                }
            });
        } else {
            schedule(sessionId);
        }
    }

    /**
     * Builds and publishes the live table in its own transaction.
     *
     * @param sessionId session
     * @return true when a table was published
     */
    boolean publishNow(UUID sessionId) {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        Boolean published = template.execute(status -> {
            SessionState state = sessions.state(sessionId);
            if (state.status() == SessionStatus.FINISHED || state.status() == SessionStatus.CANCELLED) {
                return false;
            }
            LeaderboardView built = assembler.build(sessionId, 0L, false, state.stage());
            long version = store.nextLeaderboardVersion(sessionId);
            if (store.finalLeaderboard(sessionId).isPresent()) {
                status.setRollbackOnly();
                return false;
            }
            announce(new LeaderboardView(built.sessionId(), version, false, true, built.stage(), built.generatedAt(),
                    built.overall(), built.quality(), built.speed()));
            return true;
        });
        return Boolean.TRUE.equals(published);
    }

    /**
     * Announces a table in the caller's transaction: socket message after commit, journal event at once.
     *
     * @param view table with its final version
     */
    void announce(LeaderboardView view) {
        realtime.publishAfterCommit(new RealtimeMessage(view.sessionId(), Set.of(Audience.SCREEN, Audience.ADMIN), null,
                "leaderboard.updated", view));
        events.publishEvent(new LeaderboardChanged(view.sessionId(), view.version(), view.finalTable(),
                clock.instant()));
    }

    private void schedule(UUID sessionId) {
        if (!pending.add(sessionId)) {
            return;
        }
        try {
            scheduler.schedule(() -> flush(sessionId), clock.instant().plusMillis(WINDOW_MS));
        } catch (RuntimeException e) {
            pending.remove(sessionId);
            LOG.warn("Could not schedule the leaderboard publication of session {}", sessionId, e);
        }
    }

    private void flush(UUID sessionId) {
        pending.remove(sessionId);
        try {
            publishNow(sessionId);
        } catch (ApiException e) {
            if (e.code() == ProblemCode.SESSION_NOT_FOUND) {
                LOG.debug("Session {} is gone, no leaderboard publication", sessionId);
            } else {
                LOG.warn("Leaderboard publication of session {} failed", sessionId, e);
            }
        } catch (RuntimeException e) {
            LOG.warn("Leaderboard publication of session {} failed", sessionId, e);
        }
    }
}
