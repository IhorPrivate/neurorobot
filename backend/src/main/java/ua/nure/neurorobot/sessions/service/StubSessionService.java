package ua.nure.neurorobot.sessions.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.sessions.dto.AdminSessionListResponse;
import ua.nure.neurorobot.sessions.dto.CreateSessionRequest;
import ua.nure.neurorobot.sessions.dto.CreateSessionResponse;
import ua.nure.neurorobot.sessions.dto.PauseSessionRequest;
import ua.nure.neurorobot.sessions.dto.ScreenTokenResponse;
import ua.nure.neurorobot.sessions.dto.SessionCommandRequest;
import ua.nure.neurorobot.sessions.dto.UnlockStageRequest;

/**
 * Skeleton stand-in for {@link SessionService} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/06-sessions} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubSessionService implements SessionService {

    @Override
    public CreateSessionResponse createSession(UUID adminId, CreateSessionRequest request) {
        throw new UnsupportedOperationException("SessionService.createSession is not implemented yet (feature/06-sessions)");
    }

    @Override
    public AdminSessionListResponse listAdminSessions(UUID adminId) {
        throw new UnsupportedOperationException("SessionService.listAdminSessions is not implemented yet (feature/06-sessions)");
    }

    @Override
    public SessionCommandOutcome startSession(UUID adminId, UUID sessionId, SessionCommandRequest request) {
        throw new UnsupportedOperationException("SessionService.startSession is not implemented yet (feature/06-sessions)");
    }

    @Override
    public SessionCommandOutcome pauseSession(UUID adminId, UUID sessionId, PauseSessionRequest request) {
        throw new UnsupportedOperationException("SessionService.pauseSession is not implemented yet (feature/06-sessions)");
    }

    @Override
    public SessionCommandOutcome resumeSession(UUID adminId, UUID sessionId, SessionCommandRequest request) {
        throw new UnsupportedOperationException("SessionService.resumeSession is not implemented yet (feature/06-sessions)");
    }

    @Override
    public SessionCommandOutcome unlockStage(UUID adminId, UUID sessionId, UnlockStageRequest request) {
        throw new UnsupportedOperationException("SessionService.unlockStage is not implemented yet (feature/06-sessions)");
    }

    @Override
    public SessionCommandOutcome finishSession(UUID adminId, UUID sessionId, SessionCommandRequest request) {
        throw new UnsupportedOperationException("SessionService.finishSession is not implemented yet (feature/06-sessions)");
    }

    @Override
    public SessionCommandOutcome cancelSession(UUID adminId, UUID sessionId, SessionCommandRequest request) {
        throw new UnsupportedOperationException("SessionService.cancelSession is not implemented yet (feature/06-sessions)");
    }

    @Override
    public ScreenTokenResponse rotateScreenToken(UUID adminId, UUID sessionId) {
        throw new UnsupportedOperationException("SessionService.rotateScreenToken is not implemented yet (feature/06-sessions)");
    }
}
