package ua.nure.neurorobot.auth.service;

import ua.nure.neurorobot.auth.dto.AdminMeResponse;

/**
 * Result of a successful teacher login.
 *
 * @param admin     body of the answer
 * @param setCookie complete {@code Set-Cookie} header value that sets {@code nr_admin}
 */
public record AdminLoginResult(AdminMeResponse admin, String setCookie) {
}
