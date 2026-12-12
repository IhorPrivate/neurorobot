package ua.nure.neurorobot.sessions.service;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.nure.neurorobot.auth.service.AdminPrincipal;
import ua.nure.neurorobot.auth.service.NrPrincipal;
import ua.nure.neurorobot.auth.service.ScreenPrincipal;
import ua.nure.neurorobot.auth.service.SessionAccessResolver;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.sessions.repository.GameSessionRepository;

/** What {@code auth} and {@code realtime} ask about sessions, and the viewer check of the screen routes. */
@Service
@Transactional(readOnly = true)
public class DefaultSessionAccessResolver implements SessionAccessResolver, SessionViewerAccess {

    private final GameSessionRepository sessions;
    private final SessionQuery query;

    /**
     * @param sessions session rows
     * @param query    ownership check
     */
    public DefaultSessionAccessResolver(GameSessionRepository sessions, SessionQuery query) {
        this.sessions = sessions;
        this.query = query;
    }

    @Override
    public Optional<UUID> sessionIdForScreenToken(String tokenHash) {
        return sessions.findIdByScreenTokenHash(tokenHash);
    }

    @Override
    public boolean isAdminOfSession(UUID adminId, UUID sessionId) {
        return sessions.existsByIdAndAdminId(sessionId, adminId);
    }

    @Override
    public Optional<Instant> sessionExpiresAt(UUID sessionId) {
        return sessions.findExpiresAtById(sessionId);
    }

    @Override
    public void requireViewer(NrPrincipal caller, UUID sessionId) {
        if (caller instanceof ScreenPrincipal screen && screen.sessionId().equals(sessionId)) {
            return;
        }
        if (caller instanceof AdminPrincipal admin) {
            query.requireOwnedBy(admin.adminId(), sessionId);
            return;
        }
        throw new ApiException(ProblemCode.FORBIDDEN, "This session is not yours to view.");
    }
}
