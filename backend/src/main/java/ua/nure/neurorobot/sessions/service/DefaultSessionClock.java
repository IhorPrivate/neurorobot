package ua.nure.neurorobot.sessions.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.sessions.dto.SessionStatus;

/**
 * Pause and time arithmetic over the application {@link Clock}. The lesson budget ({@link #elapsedMs}) keeps running
 * during a pause; the game clock ({@link #effectiveElapsedMs}) stops.
 */
@Service
public class DefaultSessionClock implements SessionClock {

    private final Clock clock;

    /**
     * @param clock the application clock
     */
    public DefaultSessionClock(Clock clock) {
        this.clock = clock;
    }

    @Override
    public Instant now() {
        return clock.instant();
    }

    @Override
    public boolean isFrozen(SessionState state) {
        return state.status() != SessionStatus.ACTIVE || state.paused();
    }

    @Override
    public boolean canAdvance(SessionState state) {
        return state.status() == SessionStatus.ACTIVE && !state.paused();
    }

    @Override
    public long elapsedMs(SessionTiming timing) {
        if (timing.startedAt() == null) {
            return 0L;
        }
        Instant end = timing.endedAt() != null ? timing.endedAt() : now();
        return Math.max(0L, Duration.between(timing.startedAt(), end).toMillis());
    }

    @Override
    public long effectiveElapsedMs(SessionTiming timing) {
        long elapsed = elapsedMs(timing);
        long runningPause = 0L;
        if (timing.paused() && timing.pauseStartedAt() != null) {
            Instant end = timing.endedAt() != null ? timing.endedAt() : now();
            runningPause = Math.max(0L, Duration.between(timing.pauseStartedAt(), end).toMillis());
        }
        return Math.max(0L, elapsed - timing.pauseTotalMs() - runningPause);
    }

    @Override
    public Optional<Instant> getStageDeadline(SessionState state, SessionTiming timing) {
        return Optional.empty();
    }
}
