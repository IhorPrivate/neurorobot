package ua.nure.neurorobot.sessions.service;

import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.nure.neurorobot.infra.config.NeurorobotProperties;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.realtime.service.SessionVersionSource;
import ua.nure.neurorobot.sessions.dto.SessionSnapshot;
import ua.nure.neurorobot.sessions.model.GameSession;
import ua.nure.neurorobot.sessions.repository.GameSessionRepository;

/**
 * Read access to sessions for other modules, and the session version stamped on realtime envelopes.
 * Read-only transactions join the caller's transaction, so a flushed change of the running transaction is visible.
 */
@Service
@Transactional(readOnly = true)
public class DefaultSessionQuery implements SessionQuery, SessionVersionSource {

    private final GameSessionRepository sessions;
    private final SessionMapper mapper;
    private final NeurorobotProperties properties;

    /**
     * @param sessions   session rows
     * @param mapper     entity projections
     * @param properties public base URL
     */
    public DefaultSessionQuery(GameSessionRepository sessions, SessionMapper mapper, NeurorobotProperties properties) {
        this.sessions = sessions;
        this.mapper = mapper;
        this.properties = properties;
    }

    @Override
    public SessionSnapshot snapshot(UUID sessionId) {
        return mapper.toSnapshot(load(sessionId));
    }

    @Override
    public Optional<SessionSnapshot> findByCode(String code) {
        return sessions.findByCode(code).map(mapper::toSnapshot);
    }

    @Override
    public SessionState state(UUID sessionId) {
        return mapper.toState(load(sessionId));
    }

    /** Takes a row lock, so it cannot run in a read-only transaction: it joins the caller's one or opens its own. */
    @Override
    @Transactional
    public SessionState lockForPlayerCommand(UUID sessionId) {
        GameSession s = sessions.findForShare(sessionId).orElseThrow(DefaultSessionQuery::notFound);
        return mapper.toState(s);
    }

    @Override
    public SessionTiming timing(UUID sessionId) {
        return mapper.toTiming(load(sessionId));
    }

    @Override
    public SessionWorld world(UUID sessionId) {
        GameSession s = load(sessionId);
        return new SessionWorld(s.getWorldKey(), s.getWorldVersion(), s.getSessionSeed());
    }

    @Override
    public void requireOwnedBy(UUID adminId, UUID sessionId) {
        if (sessions.existsByIdAndAdminId(sessionId, adminId)) {
            return;
        }
        if (!sessions.existsById(sessionId)) {
            throw notFound();
        }
        throw new ApiException(ProblemCode.FORBIDDEN, "The session belongs to another teacher.");
    }

    @Override
    public String joinUrl(String code) {
        String base = properties.publicBaseUrl();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + "/player/join?code=" + code;
    }

    @Override
    public long currentVersion(UUID sessionId) {
        return sessions.findStateVersionById(sessionId).orElseThrow(DefaultSessionQuery::notFound);
    }

    private GameSession load(UUID sessionId) {
        return sessions.findById(sessionId).orElseThrow(DefaultSessionQuery::notFound);
    }

    private static ApiException notFound() {
        return new ApiException(ProblemCode.SESSION_NOT_FOUND, "Session not found.");
    }
}
