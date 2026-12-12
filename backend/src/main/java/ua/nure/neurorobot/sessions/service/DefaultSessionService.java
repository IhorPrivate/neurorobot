package ua.nure.neurorobot.sessions.service;

import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.sessions.dto.AdminSessionListResponse;
import ua.nure.neurorobot.sessions.dto.AdminSessionSummaryDto;
import ua.nure.neurorobot.sessions.dto.CreateSessionRequest;
import ua.nure.neurorobot.sessions.dto.CreateSessionResponse;
import ua.nure.neurorobot.sessions.dto.PauseSessionRequest;
import ua.nure.neurorobot.sessions.dto.ScreenTokenResponse;
import ua.nure.neurorobot.sessions.dto.SessionCommandRequest;
import ua.nure.neurorobot.sessions.dto.UnlockStageRequest;
import ua.nure.neurorobot.sessions.model.GameSession;
import ua.nure.neurorobot.sessions.repository.GameSessionRepository;
import ua.nure.neurorobot.worlds.service.WorldConfigService;

/**
 * Teacher commands on sessions. Not transactional itself: each command is one transaction of {@link SessionCreation}
 * or {@link SessionCommandPipeline}.
 */
@Service
public class DefaultSessionService implements SessionService {

    private static final int LIST_SIZE = 20;

    private final SessionCreation creation;
    private final SessionCommandPipeline pipeline;
    private final GameSessionRepository sessions;
    private final SessionMapper mapper;
    private final WorldConfigService worlds;

    /**
     * @param creation creation and screen token rotation
     * @param pipeline the admin command pipeline
     * @param sessions session rows (list)
     * @param mapper   entity projections
     * @param worlds   world titles for the list
     */
    public DefaultSessionService(SessionCreation creation, SessionCommandPipeline pipeline, GameSessionRepository sessions,
                                 SessionMapper mapper, WorldConfigService worlds) {
        this.creation = creation;
        this.pipeline = pipeline;
        this.sessions = sessions;
        this.mapper = mapper;
        this.worlds = worlds;
    }

    @Override
    public CreateSessionResponse createSession(UUID adminId, CreateSessionRequest request) {
        try {
            return creation.create(adminId, request);
        } catch (DataIntegrityViolationException e) {
            // a concurrent create of the same command, or of a second live session: the second try answers
            // the replay or ACTIVE_SESSION_EXISTS in a new transaction
            return creation.create(adminId, request);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public AdminSessionListResponse listAdminSessions(UUID adminId) {
        List<GameSession> rows = sessions.findForAdminList(adminId, PageRequest.of(0, LIST_SIZE));
        List<AdminSessionSummaryDto> items = rows.stream()
                .map(s -> new AdminSessionSummaryDto(mapper.toSnapshot(s), worldTitle(s), s.getCreatedAt()))
                .toList();
        return new AdminSessionListResponse(items);
    }

    @Override
    public SessionCommandOutcome startSession(UUID adminId, UUID sessionId, SessionCommandRequest request) {
        return run(adminId, sessionId, SessionCommand.START, request.commandId(), request.expectedStateVersion(), request, null, 0);
    }

    @Override
    public SessionCommandOutcome pauseSession(UUID adminId, UUID sessionId, PauseSessionRequest request) {
        return run(adminId, sessionId, SessionCommand.PAUSE, request.commandId(), request.expectedStateVersion(), request,
                request.message(), 0);
    }

    @Override
    public SessionCommandOutcome resumeSession(UUID adminId, UUID sessionId, SessionCommandRequest request) {
        return run(adminId, sessionId, SessionCommand.RESUME, request.commandId(), request.expectedStateVersion(), request, null, 0);
    }

    @Override
    public SessionCommandOutcome unlockStage(UUID adminId, UUID sessionId, UnlockStageRequest request) {
        return run(adminId, sessionId, SessionCommand.UNLOCK, request.commandId(), request.expectedStateVersion(), request,
                null, request.stage());
    }

    @Override
    public SessionCommandOutcome finishSession(UUID adminId, UUID sessionId, SessionCommandRequest request) {
        return run(adminId, sessionId, SessionCommand.FINISH, request.commandId(), request.expectedStateVersion(), request, null, 0);
    }

    @Override
    public SessionCommandOutcome cancelSession(UUID adminId, UUID sessionId, SessionCommandRequest request) {
        return run(adminId, sessionId, SessionCommand.CANCEL, request.commandId(), request.expectedStateVersion(), request, null, 0);
    }

    @Override
    public ScreenTokenResponse rotateScreenToken(UUID adminId, UUID sessionId) {
        return creation.rotateScreenToken(adminId, sessionId);
    }

    private SessionCommandOutcome run(UUID adminId, UUID sessionId, SessionCommand command, UUID commandId,
                                      long expectedStateVersion, Object request, String pauseMessage, int requestedStage) {
        return pipeline.execute(new SessionCommandPipeline.AdminCommand(adminId, sessionId, command, commandId,
                expectedStateVersion, request, pauseMessage, requestedStage));
    }

    private String worldTitle(GameSession s) {
        try {
            return worlds.worldSummary(s.getWorldKey(), s.getWorldVersion()).title();
        } catch (ApiException e) {
            return s.getWorldKey();
        }
    }
}
