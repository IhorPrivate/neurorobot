package ua.nure.neurorobot.sessions.service;

import java.util.Objects;
import ua.nure.neurorobot.sessions.dto.SessionStatus;

/**
 * The levels of a session that were run, {@code L}: the number the rating divides by (robotics contract section 13,
 * architecture section d.1), and whether the session is over. Both are derived from the status and the stage of the
 * session and stored nowhere else. Pure.
 */
public final class SessionLevels {

    private SessionLevels() {
    }

    /**
     * Levels run of a session.
     *
     * @param status status of the session
     * @param stage  its stage: 0 lobby; ACTIVE: the open level; FINISHED: the last level run plus one; CANCELLED: unchanged
     * @return 0 for LOBBY; {@code stage} for ACTIVE and CANCELLED; {@code stage - 1} for FINISHED
     * @throws NullPointerException when {@code status} is null
     */
    public static int levelsRun(SessionStatus status, int stage) {
        Objects.requireNonNull(status, "status");
        if (status == SessionStatus.LOBBY) {
            return 0;
        }
        return status == SessionStatus.FINISHED ? stage - 1 : stage;
    }

    /**
     * Whether a session is over; told by its status, never by a stage number.
     *
     * @param status status of the session
     * @return true for FINISHED and CANCELLED
     */
    public static boolean isOver(SessionStatus status) {
        return status == SessionStatus.FINISHED || status == SessionStatus.CANCELLED;
    }
}
