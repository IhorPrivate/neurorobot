package ua.nure.neurorobot.sessions.service;

import ua.nure.neurorobot.sessions.dto.SessionSnapshot;

/**
 * Result of an admin session command (architecture section b.3).
 *
 * @param session  the session after the command (fresh, or the stored result of the same command)
 * @param replayed true when the stored result was returned; the controller then adds {@code Idempotent-Replay: true}
 */
public record SessionCommandOutcome(SessionSnapshot session, boolean replayed) {
}
