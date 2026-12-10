package ua.nure.neurorobot.sessions.dto;

/**
 * Payload of the realtime event {@code session.finished}. The final table is read by REST or arrives as
 * {@code leaderboard.updated}.
 *
 * @param session the session after the command
 * @param outcome {@code FINISHED} or {@code CANCELLED}
 */
public record SessionFinishedData(SessionSnapshot session, String outcome) {

    /** Value of {@link #outcome()} for a normal end. */
    public static final String FINISHED = "FINISHED";

    /** Value of {@link #outcome()} for an abandoned or expired session. */
    public static final String CANCELLED = "CANCELLED";
}
