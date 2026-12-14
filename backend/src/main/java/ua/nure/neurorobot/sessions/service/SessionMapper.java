package ua.nure.neurorobot.sessions.service;

import org.springframework.stereotype.Component;
import ua.nure.neurorobot.sessions.dto.SessionSnapshot;
import ua.nure.neurorobot.sessions.model.GameSession;

/** Projections of the {@link GameSession} entity: the public snapshot, the state machine state and the timing facts. */
@Component
public class SessionMapper {

    private final SessionClock clock;

    /**
     * @param clock time arithmetic and the application time
     */
    public SessionMapper(SessionClock clock) {
        this.clock = clock;
    }

    /**
     * The public state of a session, stamped with the current server time.
     *
     * @param s the entity
     * @return the snapshot of the REST contract
     */
    public SessionSnapshot toSnapshot(GameSession s) {
        SessionTiming timing = toTiming(s);
        return new SessionSnapshot(
                s.getId(),
                s.getCode(),
                s.getStatus(),
                s.getCurrentStage(),
                s.isPaused(),
                s.getPauseMessage(),
                s.getStateVersion(),
                s.getWorldKey(),
                s.getWorldVersion(),
                s.getStartedAt(),
                s.getEndedAt(),
                s.getExpiresAt(),
                clock.elapsedMs(timing),
                clock.effectiveElapsedMs(timing),
                clock.now());
    }

    /**
     * The state the machine works on.
     *
     * @param s the entity
     * @return status, stage, pause flag and the current version
     */
    public SessionState toState(GameSession s) {
        return new SessionState(s.getStatus(), s.getCurrentStage(), s.isPaused(), s.getStateVersion());
    }

    /**
     * The time facts the clock works on.
     *
     * @param s the entity
     * @return start, end and pause facts
     */
    public SessionTiming toTiming(GameSession s) {
        return new SessionTiming(s.getStartedAt(), s.getEndedAt(), s.isPaused(), s.getPauseStartedAt(), s.getPauseTotalMs());
    }
}
