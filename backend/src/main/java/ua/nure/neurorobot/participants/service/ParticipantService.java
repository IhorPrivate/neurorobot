package ua.nure.neurorobot.participants.service;

import java.util.UUID;
import ua.nure.neurorobot.participants.dto.HeartbeatResponse;
import ua.nure.neurorobot.participants.dto.JoinRequest;
import ua.nure.neurorobot.participants.dto.ParticipantCommandResponse;
import ua.nure.neurorobot.participants.dto.ReadyRequest;
import ua.nure.neurorobot.participants.dto.RecoverRequest;
import ua.nure.neurorobot.participants.dto.SessionLookupResponse;
import ua.nure.neurorobot.participants.dto.StageCompleteRequest;

/**
 * Lookup, join, recovery, readiness and presence of participants (routes of the tag Participants).
 * Called by the controllers of this module only. Owner: {@code feature/07-participants}.
 */
public interface ParticipantService {

    /**
     * Public lookup for the join screen.
     *
     * @param code join code
     * @return whether the session is joinable, and the avatar options
     * @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND
     */
    SessionLookupResponse lookupSessionByCode(String code);

    /**
     * Creates the participant with its state, stage rows, initial model and start budget in one transaction.
     * Replayed through {@code join_command_id}.
     *
     * @param request command id, session code, alias, robot name and avatar
     * @return the answer and the cookie header to set
     * @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND, ALIAS_TAKEN, SESSION_NOT_JOINABLE, COMMAND_ID_REUSED, ALIAS_REJECTED, SESSION_FULL
     */
    JoinResult joinSession(JoinRequest request);

    /**
     * Returns to an existing participant with the recovery code and rotates the token.
     *
     * @param request session code and recovery code
     * @return the answer and the cookie header to set
     * @throws ua.nure.neurorobot.infra.error.ApiException RECOVERY_FAILED
     */
    RecoverResult recoverParticipant(RecoverRequest request);

    /**
     * Lobby readiness toggle; a player command.
     *
     * @param participantId the caller
     * @param request       command id, expected state version and the flag
     * @return outcome of the command pipeline
     * @throws ua.nure.neurorobot.infra.error.ApiException STATE_VERSION_CONFLICT, COMMAND_ID_REUSED, SESSION_NOT_IN_LOBBY
     */
    CommandOutcome<ParticipantCommandResponse> setReady(UUID participantId, ReadyRequest request);

    /**
     * Presence signal; not a versioned command.
     *
     * @param participantId the caller
     * @return server time and the current versions
     */
    HeartbeatResponse heartbeat(UUID participantId);

    /**
     * Declares the current stage done (OPEN to WAITING); a player command.
     *
     * @param participantId the caller
     * @param request       command id, expected state version and the stage
     * @return outcome of the command pipeline
     * @throws ua.nure.neurorobot.infra.error.ApiException STATE_VERSION_CONFLICT, COMMAND_ID_REUSED or a guard reason
     */
    CommandOutcome<ParticipantCommandResponse> completeStage(UUID participantId, StageCompleteRequest request);
}
