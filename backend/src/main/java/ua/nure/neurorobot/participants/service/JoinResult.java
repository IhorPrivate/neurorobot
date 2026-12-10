package ua.nure.neurorobot.participants.service;

import ua.nure.neurorobot.participants.dto.JoinResponse;

/**
 * Result of joining a session.
 *
 * @param response  body of the answer; the recovery code is shown once
 * @param setCookie complete {@code Set-Cookie} header value that sets {@code nr_player}
 * @param replayed  true when the same {@code commandId} had already created this participant
 */
public record JoinResult(JoinResponse response, String setCookie, boolean replayed) {
}
