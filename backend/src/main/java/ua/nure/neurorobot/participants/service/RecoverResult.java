package ua.nure.neurorobot.participants.service;

import ua.nure.neurorobot.participants.dto.RecoverResponse;

/**
 * Result of returning to a participant with the recovery code.
 *
 * @param response  body of the answer
 * @param setCookie complete {@code Set-Cookie} header value that sets the rotated {@code nr_player}
 */
public record RecoverResult(RecoverResponse response, String setCookie) {
}
