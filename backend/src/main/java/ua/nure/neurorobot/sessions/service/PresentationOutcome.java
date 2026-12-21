package ua.nure.neurorobot.sessions.service;

import ua.nure.neurorobot.sessions.dto.PresentationDto;

/**
 * Result of the presentation command (architecture section b.3).
 *
 * @param presentation the presentation after the command (fresh, or the stored state of the same command)
 * @param replayed     true when the stored state was returned; the controller then adds {@code Idempotent-Replay: true}
 */
public record PresentationOutcome(PresentationDto presentation, boolean replayed) {
}
