package ua.nure.neurorobot.sessions.service;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import ua.nure.neurorobot.auth.service.ScreenPrincipal;
import ua.nure.neurorobot.auth.service.TokenService;
import ua.nure.neurorobot.events.api.SessionCreated;
import ua.nure.neurorobot.infra.config.NeurorobotProperties;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;
import ua.nure.neurorobot.sessions.dto.CreateSessionRequest;
import ua.nure.neurorobot.sessions.dto.CreateSessionResponse;
import ua.nure.neurorobot.sessions.dto.ScreenTokenResponse;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.model.GameSession;
import ua.nure.neurorobot.sessions.model.SessionControlEvent;
import ua.nure.neurorobot.sessions.repository.GameSessionRepository;
import ua.nure.neurorobot.sessions.repository.SessionControlEventRepository;
import ua.nure.neurorobot.worlds.service.WorldRegistry;

/**
 * Creation of sessions (join code, screen token, replay by {@code create_command_id}) and rotation of the screen token.
 * Neither sends a realtime message to a topic; both close the screen's sockets when a token stops working.
 */
@Component
public class SessionCreation {

    private static final long SEED_BOUND = 1L << 53;
    private static final List<SessionStatus> LIVE = List.of(SessionStatus.LOBBY, SessionStatus.ACTIVE);

    private final GameSessionRepository sessions;
    private final SessionControlEventRepository controlEvents;
    private final SessionCodeGenerator codes;
    private final SessionMapper mapper;
    private final SessionQuery query;
    private final WorldRegistry worlds;
    private final TokenService tokens;
    private final RealtimePublisher realtime;
    private final NeurorobotProperties properties;
    private final SessionClock clock;
    private final ObjectMapper json;
    private final ApplicationEventPublisher events;
    private final SecureRandom random = new SecureRandom();

    /**
     * @param sessions      session rows
     * @param controlEvents control log
     * @param codes         join code generator
     * @param mapper        entity projections
     * @param query         join URL
     * @param worlds        world registry (existence and activity)
     * @param tokens        screen token creation and hashing
     * @param realtime      closes screen sockets of a rotated token
     * @param properties    public base URL and session lifetime
     * @param clock         time source
     * @param json          JSON mapper of the application
     * @param events        in-transaction domain events
     */
    public SessionCreation(GameSessionRepository sessions, SessionControlEventRepository controlEvents,
                           SessionCodeGenerator codes, SessionMapper mapper, SessionQuery query, WorldRegistry worlds,
                           TokenService tokens, RealtimePublisher realtime, NeurorobotProperties properties,
                           SessionClock clock, ObjectMapper json, ApplicationEventPublisher events) {
        this.sessions = sessions;
        this.controlEvents = controlEvents;
        this.codes = codes;
        this.mapper = mapper;
        this.query = query;
        this.worlds = worlds;
        this.tokens = tokens;
        this.realtime = realtime;
        this.properties = properties;
        this.clock = clock;
        this.json = json;
        this.events = events;
    }

    /**
     * Creates a session in LOBBY, or answers the replay of an earlier create with a new screen token.
     *
     * @param adminId the teacher
     * @param request command id and world
     * @return session, join URL, screen URL and the raw screen token
     * @throws ApiException WORLD_NOT_FOUND, WORLD_NOT_ACTIVE, ACTIVE_SESSION_EXISTS, COMMAND_ID_REUSED
     */
    @Transactional
    public CreateSessionResponse create(UUID adminId, CreateSessionRequest request) {
        // only the id is read here, so that the first load of the entity is the locked one of lockOwned (R1-02)
        Optional<UUID> existing = sessions.findIdByAdminIdAndCreateCommandId(adminId, request.commandId());
        if (existing.isPresent()) {
            return replay(adminId, existing.get(), request);
        }
        worlds.get(request.worldKey(), request.worldVersion());
        boolean active = worlds.listActive().stream()
                .anyMatch(m -> m.key().equals(request.worldKey()) && m.version().equals(request.worldVersion()));
        if (!active) {
            throw new ApiException(ProblemCode.WORLD_NOT_ACTIVE, "The world version is not active.");
        }
        if (sessions.existsByAdminIdAndStatusIn(adminId, LIVE)) {
            // a twin create of the same command may have committed since the first lookup (R1-01): replay it
            Optional<UUID> twin = sessions.findIdByAdminIdAndCreateCommandId(adminId, request.commandId());
            if (twin.isPresent()) {
                return replay(adminId, twin.get(), request);
            }
            throw new ApiException(ProblemCode.ACTIVE_SESSION_EXISTS, "Finish or cancel the current session first.");
        }
        Instant now = clock.now();
        String rawToken = tokens.newToken();
        GameSession s = new GameSession();
        s.setCode(codes.newUniqueCode());
        s.setAdminId(adminId);
        s.setWorldKey(request.worldKey());
        s.setWorldVersion(request.worldVersion());
        s.setStatus(SessionStatus.LOBBY);
        s.setCurrentStage(0);
        s.setSettings(json.createObjectNode());
        s.setSessionSeed(random.nextLong(SEED_BOUND));
        s.setScreenTokenHash(tokens.hash(rawToken));
        s.setCreateCommandId(request.commandId());
        s.setStateVersion(0L);
        s.setCreatedAt(now);
        s.setExpiresAt(now.plus(properties.limits().sessionLifetime()));
        GameSession saved = sessions.saveAndFlush(s);
        controlEvents.save(controlRow(saved, "CREATE", request.commandId(), tree(request), json.createObjectNode(), now));
        events.publishEvent(new SessionCreated(saved.getId(), adminId, 0L, saved.getWorldKey(), saved.getWorldVersion(), now));
        return new CreateSessionResponse(mapper.toSnapshot(saved), query.joinUrl(saved.getCode()),
                screenUrl(saved.getId(), rawToken), rawToken);
    }

    /**
     * Issues a new screen token; the earlier token, its cookies and the screen's sockets stop working.
     *
     * @param adminId   the teacher
     * @param sessionId the session
     * @return the new token and the screen URL
     * @throws ApiException SESSION_NOT_FOUND, FORBIDDEN, SESSION_FINISHED
     */
    @Transactional
    public ScreenTokenResponse rotateScreenToken(UUID adminId, UUID sessionId) {
        GameSession s = lockOwned(adminId, sessionId);
        if (s.getStatus() == SessionStatus.FINISHED || s.getStatus() == SessionStatus.CANCELLED) {
            throw new ApiException(ProblemCode.SESSION_FINISHED, "The session is over.");
        }
        String rawToken = issueToken(s);
        return new ScreenTokenResponse(s.getId(), screenUrl(s.getId(), rawToken), rawToken);
    }

    /** Decision D2: the replay answers the same session with a new screen token (the raw token is never stored). */
    private CreateSessionResponse replay(UUID adminId, UUID sessionId, CreateSessionRequest request) {
        GameSession s = lockOwned(adminId, sessionId);
        if (!s.getWorldKey().equals(request.worldKey()) || !s.getWorldVersion().equals(request.worldVersion())) {
            throw new ApiException(ProblemCode.COMMAND_ID_REUSED, "The command id was used for another world.");
        }
        String rawToken = issueToken(s);
        return new CreateSessionResponse(mapper.toSnapshot(s), query.joinUrl(s.getCode()),
                screenUrl(s.getId(), rawToken), rawToken);
    }

    private GameSession lockOwned(UUID adminId, UUID sessionId) {
        GameSession s = sessions.findForUpdate(sessionId)
                .orElseThrow(() -> new ApiException(ProblemCode.SESSION_NOT_FOUND, "Session not found."));
        if (!s.getAdminId().equals(adminId)) {
            throw new ApiException(ProblemCode.FORBIDDEN, "The session belongs to another teacher.");
        }
        return s;
    }

    /** New token and hash, control row SCREEN_TOKEN (no version change), screen sockets closed after the commit. */
    private String issueToken(GameSession s) {
        String rawToken = tokens.newToken();
        s.setScreenTokenHash(tokens.hash(rawToken));
        sessions.saveAndFlush(s);
        controlEvents.save(controlRow(s, "SCREEN_TOKEN", UUID.randomUUID(), json.createObjectNode(),
                json.createObjectNode(), clock.now()));
        String principal = new ScreenPrincipal(s.getId()).getName();
        afterCommit(() -> realtime.disconnect(principal));
        return rawToken;
    }

    private String screenUrl(UUID sessionId, String rawToken) {
        return baseUrl() + "/screen/" + sessionId + "#token=" + rawToken;
    }

    private String baseUrl() {
        String base = properties.publicBaseUrl();
        return base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }

    private SessionControlEvent controlRow(GameSession s, String eventType, UUID commandId, JsonNode payload,
                                           JsonNode result, Instant now) {
        SessionControlEvent row = new SessionControlEvent();
        row.setSessionId(s.getId());
        row.setAdminId(s.getAdminId());
        row.setEventType(eventType);
        row.setCommandId(commandId);
        row.setSessionVersion(s.getStateVersion());
        row.setPayload(payload);
        row.setResultPayload(result);
        row.setCreatedAt(now);
        return row;
    }

    private JsonNode tree(Object request) {
        return json.readTree(json.writeValueAsString(request));
    }

    private static void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }
}
