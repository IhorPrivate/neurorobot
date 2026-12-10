package ua.nure.neurorobot.sessions.service;

import java.time.Instant;
import java.util.Optional;

/** Pause and time arithmetic of a session. The only component that reads the application clock for game time. */
public interface SessionClock {

    /** Current instant of the application clock. */
    Instant now();

    /** True when nothing of the game may progress: the session is paused, or it is not ACTIVE. */
    boolean isFrozen(SessionState state);

    /** True when simulations and training may execute their next tick or episode: ACTIVE and not paused. */
    boolean canAdvance(SessionState state);

    /** Wall-clock milliseconds since the start, pauses included; 0 before the start; fixed after the end. */
    long elapsedMs(SessionTiming timing);

    /** Milliseconds of play since the start: {@link #elapsedMs} minus finished pauses and the running pause. */
    long effectiveElapsedMs(SessionTiming timing);

    /** Deadline of the current stage. Always empty in V1: stages are closed by the teacher, not by a timer. */
    Optional<Instant> getStageDeadline(SessionState state, SessionTiming timing);
}
