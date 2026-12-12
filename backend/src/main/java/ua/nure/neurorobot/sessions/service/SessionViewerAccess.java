package ua.nure.neurorobot.sessions.service;

import java.util.UUID;
import ua.nure.neurorobot.auth.service.NrPrincipal;

/**
 * Port for routes under {@code /screen/{sessionId}/**} and other read routes shared by the teacher and the projector:
 * the owning service decides whether the caller may look at the session (architecture section b.2).
 */
public interface SessionViewerAccess {

    /**
     * Passes when the caller is the screen of that session, or the admin who owns it.
     *
     * @param caller    the authenticated caller
     * @param sessionId the session that is read
     * @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND (unknown session, admin caller) or FORBIDDEN
     */
    void requireViewer(NrPrincipal caller, UUID sessionId);
}
