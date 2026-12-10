package ua.nure.neurorobot.sessions.service;

import java.util.UUID;
import ua.nure.neurorobot.sessions.dto.AdminSessionListResponse;
import ua.nure.neurorobot.sessions.dto.CreateSessionRequest;
import ua.nure.neurorobot.sessions.dto.CreateSessionResponse;
import ua.nure.neurorobot.sessions.dto.PauseSessionRequest;
import ua.nure.neurorobot.sessions.dto.ScreenTokenResponse;
import ua.nure.neurorobot.sessions.dto.SessionCommandRequest;
import ua.nure.neurorobot.sessions.dto.UnlockStageRequest;

/**
 * Teacher commands on sessions (routes of the tag Sessions). Every command follows architecture section b.3.
 * Called by the controllers of this module only. Owner: {@code feature/06-sessions}.
 */
public interface SessionService {

    /**
     * Creates a session in LOBBY with its join code and screen token. Replayed through {@code create_command_id}.
     *
     * @param adminId the caller
     * @param request command id and world
     * @return the session, the join URL and the screen URL
     * @throws ua.nure.neurorobot.infra.error.ApiException WORLD_NOT_FOUND, WORLD_NOT_ACTIVE, ACTIVE_SESSION_EXISTS, COMMAND_ID_REUSED
     */
    CreateSessionResponse createSession(UUID adminId, CreateSessionRequest request);

    /**
     * The caller's sessions, newest first, the live one first.
     *
     * @param adminId the caller
     * @return at most 20 sessions
     */
    AdminSessionListResponse listAdminSessions(UUID adminId);

    /**
     * LOBBY to ACTIVE, stage 1.
     *
     * @param adminId   the caller; must own the session
     * @param sessionId the session
     * @param request   command id and expected session version
     * @return the session after the command
     * @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND, FORBIDDEN, STATE_VERSION_CONFLICT, COMMAND_ID_REUSED, ILLEGAL_TRANSITION
     */
    SessionCommandOutcome startSession(UUID adminId, UUID sessionId, SessionCommandRequest request);

    /**
     * Global pause.
     *
     * @param adminId   the caller; must own the session
     * @param sessionId the session
     * @param request   command id, expected session version and the optional message
     * @return the session after the command
     * @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND, FORBIDDEN, STATE_VERSION_CONFLICT, COMMAND_ID_REUSED, ILLEGAL_TRANSITION
     */
    SessionCommandOutcome pauseSession(UUID adminId, UUID sessionId, PauseSessionRequest request);

    /**
     * Ends the pause.
     *
     * @param adminId   the caller; must own the session
     * @param sessionId the session
     * @param request   command id and expected session version
     * @return the session after the command
     * @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND, FORBIDDEN, STATE_VERSION_CONFLICT, COMMAND_ID_REUSED, ILLEGAL_TRANSITION
     */
    SessionCommandOutcome resumeSession(UUID adminId, UUID sessionId, SessionCommandRequest request);

    /**
     * Closes the current stage for everyone and opens the next one.
     *
     * @param adminId   the caller; must own the session
     * @param sessionId the session
     * @param request   command id, expected session version and the stage to open
     * @return the session after the command
     * @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND, FORBIDDEN, STATE_VERSION_CONFLICT, COMMAND_ID_REUSED, ILLEGAL_TRANSITION
     */
    SessionCommandOutcome unlockStage(UUID adminId, UUID sessionId, UnlockStageRequest request);

    /**
     * Ends the session and freezes the final leaderboard.
     *
     * @param adminId   the caller; must own the session
     * @param sessionId the session
     * @param request   command id and expected session version
     * @return the session after the command
     * @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND, FORBIDDEN, STATE_VERSION_CONFLICT, COMMAND_ID_REUSED, ILLEGAL_TRANSITION
     */
    SessionCommandOutcome finishSession(UUID adminId, UUID sessionId, SessionCommandRequest request);

    /**
     * Abandons a LOBBY or ACTIVE session without a final table.
     *
     * @param adminId   the caller; must own the session
     * @param sessionId the session
     * @param request   command id and expected session version
     * @return the session after the command
     * @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND, FORBIDDEN, STATE_VERSION_CONFLICT, COMMAND_ID_REUSED, ILLEGAL_TRANSITION
     */
    SessionCommandOutcome cancelSession(UUID adminId, UUID sessionId, SessionCommandRequest request);

    /**
     * Issues a new screen token; the previous token and its cookies stop working.
     *
     * @param adminId   the caller; must own the session
     * @param sessionId the session
     * @return the new token and screen URL
     * @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND, FORBIDDEN, SESSION_FINISHED
     */
    ScreenTokenResponse rotateScreenToken(UUID adminId, UUID sessionId);
}
