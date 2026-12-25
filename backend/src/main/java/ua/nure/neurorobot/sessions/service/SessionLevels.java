package ua.nure.neurorobot.sessions.service;

import ua.nure.neurorobot.sessions.dto.SessionStatus;

/**
 * The levels of a session that were run, {@code L}: the number the rating divides by (robotics contract section 13,
 * architecture section d.1). It is derived from the status and the stage of the session and stored nowhere else. Pure.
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
     */
    public static int levelsRun(SessionStatus status, int stage) {
        return switch (status) {
            case LOBBY -> 0;
            case ACTIVE, CANCELLED -> stage;
            case FINISHED -> stage - 1;
        };
    }
}
