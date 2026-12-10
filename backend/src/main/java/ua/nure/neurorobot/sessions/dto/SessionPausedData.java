package ua.nure.neurorobot.sessions.dto;

/**
 * Payload of the realtime event {@code session.paused}; the teacher's message is {@code session.pauseMessage}.
 *
 * @param session the session after the command
 */
public record SessionPausedData(SessionSnapshot session) {
}
