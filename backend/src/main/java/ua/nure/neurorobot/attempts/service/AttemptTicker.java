package ua.nure.neurorobot.attempts.service;

import jakarta.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.attempts.config.AttemptsProperties;
import ua.nure.neurorobot.attempts.dto.AttemptStatus;
import ua.nure.neurorobot.attempts.model.Attempt;
import ua.nure.neurorobot.attempts.repository.AttemptRepository;
import ua.nure.neurorobot.events.api.SessionPaused;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.events.api.SessionResumed;
import ua.nure.neurorobot.models.service.ModelQuery;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.sessions.service.SessionClock;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.worlds.service.WorldConfigService;

/**
 * Paces the RUNNING attempts: one fixed-rate task per run on a small platform-thread pool, one recorded and announced
 * tick per {@code tickIntervalMs}. A run keeps no game state in memory (every tick rebuilds it from the attempt row), so
 * pause, resume, reconnect and a restart of the application are the same case: start the task again. Nothing escapes a
 * task, because an exception that does would silently end a fixed-rate task.
 */
@Component
public class AttemptTicker {

    private static final Logger LOG = LoggerFactory.getLogger(AttemptTicker.class);

    private final TickProcessor processor;
    private final ModelQuery models;
    private final SessionQuery sessions;
    private final SessionClock sessionClock;
    private final AttemptRepository attempts;
    private final ParticipantDirectory directory;
    private final WorldConfigService worldConfig;
    private final int maxTickFailures;
    private final ScheduledThreadPoolExecutor pool;
    private final Map<UUID, Run> runs = new ConcurrentHashMap<>();

    AttemptTicker(TickProcessor processor, ModelQuery models, SessionQuery sessions, SessionClock sessionClock,
                  AttemptRepository attempts, ParticipantDirectory directory, WorldConfigService worldConfig,
                  AttemptsProperties properties) {
        this.processor = processor;
        this.models = models;
        this.sessions = sessions;
        this.sessionClock = sessionClock;
        this.attempts = attempts;
        this.directory = directory;
        this.worldConfig = worldConfig;
        this.maxTickFailures = properties.maxTickFailures();
        this.pool = new ScheduledThreadPoolExecutor(properties.tickerThreads(),
                Thread.ofPlatform().name("attempt-tick-", 0).daemon(true).factory());
        this.pool.setRemoveOnCancelPolicy(true);
    }

    /** One scheduled run. The task of a run never overlaps itself, so its fields are touched by one thread at a time. */
    private static final class Run {
        private final TickTarget target;
        private volatile boolean cancelled;
        private volatile ScheduledFuture<?> future;
        private volatile ModelSnapshot model;
        private volatile int failures;

        private Run(TickTarget target) {
            this.target = target;
        }
    }

    /**
     * Starts pacing a run; a run that is already scheduled is left alone.
     *
     * @param target the run
     */
    void start(TickTarget target) {
        try {
            runs.compute(target.attemptId(), (id, old) -> old != null && !old.cancelled ? old : schedule(target));
        } catch (RejectedExecutionException e) {
            LOG.warn("Attempt {} was not scheduled: the ticker is shut down", target.attemptId());
        }
    }

    private Run schedule(TickTarget target) {
        Run run = new Run(target);
        run.future = pool.scheduleAtFixedRate(() -> runTick(run), target.tickIntervalMs(), target.tickIntervalMs(),
                TimeUnit.MILLISECONDS);
        return run;
    }

    private void runTick(Run run) {
        if (run.cancelled) {
            return;
        }
        try {
            ModelSnapshot model = run.model;
            if (model == null) {
                model = models.snapshot(run.target.participantId(), run.target.modelId());
                run.model = model;
            }
            TickOutcome outcome = processor.tick(run.target, model);
            switch (outcome) {
                case CONTINUE -> run.failures = 0;
                case FINISHED, STOPPED -> park(run);
                case FROZEN -> {
                    park(run);
                    restartIfAdvancing(run.target);
                }
            }
        } catch (ObjectOptimisticLockingFailureException e) {
            // The other writer is the last tick of an older, cancelled run of the same attempt, or a settlement or
            // abort. Parking here would end the only live run for good; the next tick re-reads the row instead
            // (STOPPED once the attempt is over), and failures in a row still park the run after maxTickFailures.
            fail(run, e);
        } catch (ApiException e) {
            if (e.code() == ProblemCode.SESSION_NOT_FOUND || e.code() == ProblemCode.PARTICIPANT_NOT_FOUND) {
                LOG.debug("The session or participant of attempt {} is gone; its run is parked", run.target.attemptId());
                park(run);
            } else {
                fail(run, e);
            }
        } catch (Throwable e) {
            fail(run, e);
        }
    }

    private void fail(Run run, Throwable error) {
        int failures = run.failures + 1;
        run.failures = failures;
        if (failures >= maxTickFailures) {
            LOG.error("Attempt {} failed {} ticks in a row ({}); its run is parked and stays RUNNING until the session is"
                    + " resumed or restarted", run.target.attemptId(), failures, error.getClass().getSimpleName(), error);
            park(run);
        } else {
            LOG.warn("Tick of attempt {} failed ({}); it is retried at the next interval unless its run was cancelled",
                    run.target.attemptId(), error.getClass().getSimpleName(), error);
        }
    }

    private void park(Run run) {
        run.cancelled = true;
        ScheduledFuture<?> future = run.future;
        if (future != null) {
            future.cancel(false);
        }
        runs.remove(run.target.attemptId(), run);
    }

    /** Closes the race with a resume that committed while a frozen tick was running. */
    private void restartIfAdvancing(TickTarget target) {
        if (sessionClock.canAdvance(sessions.state(target.sessionId()))) {
            start(target);
        }
    }

    /**
     * Parks every run of the session: a paused session records no tick.
     *
     * @param event the pause, delivered after the commit of the teacher's command
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onPaused(SessionPaused event) {
        List<TickTarget> parked = new ArrayList<>();
        for (Run run : List.copyOf(runs.values())) {
            if (run.target.sessionId().equals(event.sessionId())) {
                park(run);
                parked.add(run.target);
            }
        }
        if (parked.isEmpty()) {
            return;
        }
        // A resume that committed before this listener ran has already started these runs again and was undone above:
        // re-check the session on the pool, in a fresh transaction (here the committed command's context is still bound).
        try {
            pool.execute(() -> restartAllIfAdvancing(event.sessionId(), parked));
        } catch (RejectedExecutionException e) {
            LOG.warn("Session {} was not re-checked after the pause: the ticker is shut down", event.sessionId());
        }
    }

    private void restartAllIfAdvancing(UUID sessionId, List<TickTarget> targets) {
        try {
            if (sessionClock.canAdvance(sessions.state(sessionId))) {
                targets.forEach(this::start);
            }
        } catch (RuntimeException e) {
            LOG.error("Session {} was not re-checked after the pause ({}); its runs are parked and stay RUNNING until the"
                    + " session is resumed or restarted", sessionId, e.getClass().getSimpleName(), e);
        }
    }

    /**
     * Starts the RUNNING attempts of the session again. The work runs on the ticker pool, not in the committing thread.
     *
     * @param event the resume, delivered after the commit of the teacher's command
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onResumed(SessionResumed event) {
        try {
            pool.execute(() -> {
                try {
                    resumeSession(event.sessionId());
                } catch (RuntimeException e) {
                    LOG.error("Resuming the attempts of session {} failed", event.sessionId(), e);
                }
            });
        } catch (RejectedExecutionException e) {
            LOG.warn("Session {} was not resumed: the ticker is shut down", event.sessionId());
        }
    }

    void resumeSession(UUID sessionId) {
        if (!sessionClock.canAdvance(sessions.state(sessionId))) {
            return;
        }
        List<UUID> ids = directory.idsBySession(sessionId);
        if (ids.isEmpty()) {
            return;
        }
        for (Attempt attempt : attempts.findByParticipantIdInAndStatus(ids, AttemptStatus.RUNNING)) {
            try {
                start(targetOf(attempt, sessionId));
            } catch (RuntimeException e) {
                LOG.error("Attempt {} was not resumed ({}); its run is parked and stays RUNNING until the session is"
                        + " resumed or restarted", attempt.getId(), e.getClass().getSimpleName(), e);
            }
        }
    }

    /** Resumes the RUNNING attempts once the application is ready. */
    @EventListener(ApplicationReadyEvent.class)
    void onReady() {
        resumeRunning();
    }

    /**
     * Starts every RUNNING attempt of a session that can advance; attempts of paused or finished sessions stay parked.
     * A restart settles nothing: it continues from the rows.
     */
    public void resumeRunning() {
        Map<UUID, Boolean> advancing = new HashMap<>();
        for (Attempt attempt : attempts.findByStatusOrderByStartedAtAsc(AttemptStatus.RUNNING)) {
            try {
                UUID sessionId = directory.sessionIdOf(attempt.getParticipantId());
                boolean canAdvance = advancing.computeIfAbsent(sessionId,
                        id -> sessionClock.canAdvance(sessions.state(id)));
                if (canAdvance) {
                    start(targetOf(attempt, sessionId));
                }
            } catch (RuntimeException e) {
                LOG.warn("Attempt {} was not resumed after the start ({})", attempt.getId(), e.getClass().getSimpleName());
            }
        }
    }

    /**
     * Number of runs that are scheduled now.
     *
     * @return the count
     */
    public int liveRuns() {
        return runs.size();
    }

    private TickTarget targetOf(Attempt attempt, UUID sessionId) {
        int interval = worldConfig.getStageDefinition(attempt.getWorldKey(), attempt.getWorldVersion(),
                attempt.getStageNo()).tickIntervalMs();
        return new TickTarget(attempt.getId(), attempt.getParticipantId(), sessionId, attempt.getModelId(), interval);
    }

    /** Stops the pool; the rows of unfinished attempts stay RUNNING and continue after the next start. */
    @PreDestroy
    void stop() {
        pool.shutdownNow();
        runs.clear();
    }
}
