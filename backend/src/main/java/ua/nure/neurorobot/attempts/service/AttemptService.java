package ua.nure.neurorobot.attempts.service;

import java.util.UUID;
import ua.nure.neurorobot.attempts.dto.AttemptListResponse;
import ua.nure.neurorobot.attempts.dto.AttemptReplay;
import ua.nure.neurorobot.attempts.dto.StartAttemptRequest;
import ua.nure.neurorobot.attempts.dto.StartAttemptResponse;
import ua.nure.neurorobot.participants.service.CommandOutcome;

/**
 * Scored-run routes of a participant and the read-only inspector routes of the teacher (routes of the tag Attempts).
 * Called by the controllers of this module only. Owner: {@code feature/10-attempts}.
 */
public interface AttemptService {

    /**
     * Starts a scored attempt with the current model frozen; a player command.
     *
     * @param participantId the caller
     * @param request       command id and expected state version
     * @return outcome of the command pipeline (status 201)
     * @throws ua.nure.neurorobot.infra.error.ApiException ATTEMPT_LIMIT_REACHED, NO_MODEL, STATE_VERSION_CONFLICT, COMMAND_ID_REUSED or a guard reason
     */
    CommandOutcome<StartAttemptResponse> startAttempt(UUID participantId, StartAttemptRequest request);

    /**
     * The caller's attempts ordered by stage and attempt number.
     *
     * @param participantId the caller
     * @param stage         1 to 5, or null for all
     * @return at most 15 attempts: three per level, up to five levels
     */
    AttemptListResponse listAttempts(UUID participantId, Integer stage);

    /**
     * Complete record of one own attempt.
     *
     * @param participantId the caller
     * @param attemptId     the attempt
     * @return the replay
     * @throws ua.nure.neurorobot.infra.error.ApiException ATTEMPT_NOT_FOUND
     */
    AttemptReplay getAttemptReplay(UUID participantId, UUID attemptId);

    /**
     * Inspector: attempts of a participant.
     *
     * @param adminId       the caller; must own the session
     * @param sessionId     the session
     * @param participantId a participant of the session
     * @param stage         1 to 5, or null for all
     * @return at most 15 attempts: three per level, up to five levels
     * @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND, FORBIDDEN, PARTICIPANT_NOT_FOUND
     */
    AttemptListResponse inspectAttempts(UUID adminId, UUID sessionId, UUID participantId, Integer stage);

    /**
     * Inspector: complete record of one attempt of a participant.
     *
     * @param adminId       the caller; must own the session
     * @param sessionId     the session
     * @param participantId a participant of the session
     * @param attemptId     the attempt
     * @return the replay
     * @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND, FORBIDDEN, PARTICIPANT_NOT_FOUND, ATTEMPT_NOT_FOUND
     */
    AttemptReplay inspectAttemptReplay(UUID adminId, UUID sessionId, UUID participantId, UUID attemptId);
}
