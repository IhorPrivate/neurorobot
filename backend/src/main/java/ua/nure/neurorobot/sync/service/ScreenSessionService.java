package ua.nure.neurorobot.sync.service;

import java.util.UUID;
import ua.nure.neurorobot.sync.dto.ScreenSessionResponse;

/**
 * Assembles the projector view of a session (route {@code getScreenSession}). Read-only transaction.
 * Called by the controllers of this module only. Owner: {@code feature/06-sessions}.
 */
public interface ScreenSessionService {

    /**
     * Public data of a session: state, join URL, head count. Access to the session is decided by the path
     * rules of the security configuration (architecture section b.2).
     *
     * @param sessionId the session
     * @return the projector view
     * @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND
     */
    ScreenSessionResponse getScreenSession(UUID sessionId);

    /**
     * Same view for a caller: the session viewer check runs first.
     *
     * @param caller    the authenticated screen or admin
     * @param sessionId the session
     * @return the projector view
     * @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND, FORBIDDEN
     */
    ScreenSessionResponse getScreenSession(ua.nure.neurorobot.auth.service.NrPrincipal caller, UUID sessionId);
}
