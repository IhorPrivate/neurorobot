package ua.nure.neurorobot.sessions.service;

import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Skeleton stand-in for {@link SessionClock} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/06-sessions} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubSessionClock implements SessionClock {

    @Override
    public Instant now() {
        throw new UnsupportedOperationException("SessionClock.now is not implemented yet (feature/06-sessions)");
    }

    @Override
    public boolean isFrozen(SessionState state) {
        throw new UnsupportedOperationException("SessionClock.isFrozen is not implemented yet (feature/06-sessions)");
    }

    @Override
    public boolean canAdvance(SessionState state) {
        throw new UnsupportedOperationException("SessionClock.canAdvance is not implemented yet (feature/06-sessions)");
    }

    @Override
    public long elapsedMs(SessionTiming timing) {
        throw new UnsupportedOperationException("SessionClock.elapsedMs is not implemented yet (feature/06-sessions)");
    }

    @Override
    public long effectiveElapsedMs(SessionTiming timing) {
        throw new UnsupportedOperationException("SessionClock.effectiveElapsedMs is not implemented yet (feature/06-sessions)");
    }

    @Override
    public Optional<Instant> getStageDeadline(SessionState state, SessionTiming timing) {
        return Optional.empty();
    }
}
