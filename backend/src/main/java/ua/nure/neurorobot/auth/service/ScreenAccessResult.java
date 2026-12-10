package ua.nure.neurorobot.auth.service;

import ua.nure.neurorobot.auth.dto.ScreenAccessResponse;

/**
 * Result of exchanging a screen token for the screen cookie.
 *
 * @param response  body of the answer
 * @param setCookie complete {@code Set-Cookie} header value that sets {@code nr_screen}
 */
public record ScreenAccessResult(ScreenAccessResponse response, String setCookie) {
}
