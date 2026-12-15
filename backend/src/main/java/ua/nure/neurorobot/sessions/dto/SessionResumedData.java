package ua.nure.neurorobot.sessions.dto;

/**
 * Payload of the realtime event {@code session.resumed}.
 *
 * @param session the session after the command
 */
public record SessionResumedData(SessionSnapshot session) {
}
