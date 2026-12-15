package ua.nure.neurorobot.sessions.dto;

/**
 * Payload of the realtime event {@code session.updated} (events.md section 4).
 *
 * @param session the session after the command
 * @param change  {@code STARTED} or {@code STAGE_UNLOCKED}
 */
public record SessionUpdatedData(SessionSnapshot session, String change) {

    /** Value of {@link #change()} when the session was started. */
    public static final String STARTED = "STARTED";

    /** Value of {@link #change()} when the next stage was unlocked. */
    public static final String STAGE_UNLOCKED = "STAGE_UNLOCKED";
}
