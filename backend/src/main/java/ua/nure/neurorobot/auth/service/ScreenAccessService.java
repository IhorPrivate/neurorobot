package ua.nure.neurorobot.auth.service;

import java.util.UUID;
import ua.nure.neurorobot.auth.dto.ScreenAccessRequest;

/**
 * Exchange of the read-only screen token for the screen cookie (route {@code openScreenAccess}).
 * Called by the controllers of this module only. Owner: {@code feature/06-sessions}.
 */
public interface ScreenAccessService {

    /**
     * Verifies the screen token of a session and issues the screen cookie.
     *
     * @param sessionId session of the screen URL
     * @param request   the token from the URL fragment
     * @return the answer and the cookie header to set
     * @throws ua.nure.neurorobot.infra.error.ApiException SCREEN_TOKEN_INVALID
     */
    ScreenAccessResult openScreenAccess(UUID sessionId, ScreenAccessRequest request);
}
