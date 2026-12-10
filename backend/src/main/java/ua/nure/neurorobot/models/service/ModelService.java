package ua.nure.neurorobot.models.service;

import java.util.List;
import java.util.UUID;
import ua.nure.neurorobot.models.dto.ArchitectureRequest;
import ua.nure.neurorobot.models.dto.DecisionTraceResponse;
import ua.nure.neurorobot.models.dto.ModelCommandResponse;
import ua.nure.neurorobot.models.dto.ModelDiffResponse;
import ua.nure.neurorobot.models.dto.ModelDto;
import ua.nure.neurorobot.models.dto.ModelHistoryResponse;
import ua.nure.neurorobot.models.dto.RollbackRequest;
import ua.nure.neurorobot.models.dto.WeightsPatchRequest;
import ua.nure.neurorobot.participants.service.CommandOutcome;

/**
 * Model routes of a participant and the read-only inspector routes of the teacher (routes of the tag Models).
 * Called by the controllers of this module only. Owner: {@code feature/08-models}.
 */
public interface ModelService {

    /**
     * The caller's current model, or one of its own versions.
     *
     * @param participantId the caller
     * @param modelId       a version of the caller, or null for the current model
     * @return the model with architecture and parameters
     * @throws ua.nure.neurorobot.infra.error.ApiException MODEL_NOT_FOUND, NO_MODEL
     */
    ModelDto getCurrentModel(UUID participantId, UUID modelId);

    /**
     * Version history of the caller, newest first.
     *
     * @param participantId the caller
     * @return versions without parameters
     */
    ModelHistoryResponse listModelVersions(UUID participantId);

    /**
     * Replaces the hidden layers; a player command that creates a new version.
     *
     * @param participantId the caller
     * @param request       command id, expected state version and the hidden layers
     * @return outcome of the command pipeline
     * @throws ua.nure.neurorobot.infra.error.ApiException ARCHITECTURE_NOT_ALLOWED, MODEL_VERSION_LIMIT, STATE_VERSION_CONFLICT, COMMAND_ID_REUSED or a guard reason
     */
    CommandOutcome<ModelCommandResponse> changeArchitecture(UUID participantId, ArchitectureRequest request);

    /**
     * Sets individual weights and biases; a player command that creates a new version.
     *
     * @param participantId the caller
     * @param request       command id, expected state version and the changes
     * @return outcome of the command pipeline
     * @throws ua.nure.neurorobot.infra.error.ApiException WEIGHT_NOT_EDITABLE, WEIGHT_INDEX_OUT_OF_RANGE, MODEL_VERSION_LIMIT, STATE_VERSION_CONFLICT, COMMAND_ID_REUSED or a guard reason
     */
    CommandOutcome<ModelCommandResponse> patchWeights(UUID participantId, WeightsPatchRequest request);

    /**
     * Makes an earlier own version current again as a new version; a player command.
     *
     * @param participantId the caller
     * @param request       command id, expected state version and the target version
     * @return outcome of the command pipeline
     * @throws ua.nure.neurorobot.infra.error.ApiException MODEL_NOT_FOUND, ROLLBACK_TARGET_INVALID, MODEL_VERSION_LIMIT, STATE_VERSION_CONFLICT, COMMAND_ID_REUSED or a guard reason
     */
    CommandOutcome<ModelCommandResponse> rollbackModel(UUID participantId, RollbackRequest request);

    /**
     * Before and after of every weight and bias between two own versions.
     *
     * @param participantId the caller
     * @param from          older version, or null for the parent of {@code to}
     * @param to            newer version, or null for the current model
     * @return the difference
     * @throws ua.nure.neurorobot.infra.error.ApiException MODEL_NOT_FOUND
     */
    ModelDiffResponse getModelDiff(UUID participantId, UUID from, UUID to);

    /**
     * The real forward pass of a model for one observation. Exactly one mode: {@code observation} (optionally
     * with {@code modelId}), or {@code attemptId} with {@code stepNo}.
     *
     * @param participantId the caller
     * @param modelId       a version of the caller, or null
     * @param observation   feature values in the order of the model's observation keys, or null
     * @param attemptId     attempt of a recorded step, or null
     * @param stepNo        number of the recorded step, or null
     * @return activations, weighted sums, contributions and action scores
     * @throws ua.nure.neurorobot.infra.error.ApiException MALFORMED_REQUEST, MODEL_NOT_FOUND, ATTEMPT_NOT_FOUND, OBSERVATION_SIZE_MISMATCH, OBSERVATION_OUT_OF_RANGE
     */
    DecisionTraceResponse getDecisionTrace(UUID participantId, UUID modelId, List<Double> observation, UUID attemptId, Integer stepNo);

    /**
     * Inspector: a participant's model.
     *
     * @param adminId       the caller; must own the session
     * @param sessionId     the session
     * @param participantId a participant of the session
     * @param modelId       a version of the participant, or null for the current model
     * @return the model with architecture and parameters
     * @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND, FORBIDDEN, PARTICIPANT_NOT_FOUND, MODEL_NOT_FOUND
     */
    ModelDto inspectModel(UUID adminId, UUID sessionId, UUID participantId, UUID modelId);

    /**
     * Inspector: a participant's version history.
     *
     * @param adminId       the caller; must own the session
     * @param sessionId     the session
     * @param participantId a participant of the session
     * @return versions without parameters
     * @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND, FORBIDDEN, PARTICIPANT_NOT_FOUND
     */
    ModelHistoryResponse inspectModelVersions(UUID adminId, UUID sessionId, UUID participantId);

    /**
     * Inspector: difference between two versions of a participant.
     *
     * @param adminId       the caller; must own the session
     * @param sessionId     the session
     * @param participantId a participant of the session
     * @param from          older version, or null
     * @param to            newer version, or null
     * @return the difference
     * @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND, FORBIDDEN, PARTICIPANT_NOT_FOUND, MODEL_NOT_FOUND
     */
    ModelDiffResponse inspectModelDiff(UUID adminId, UUID sessionId, UUID participantId, UUID from, UUID to);

    /**
     * Inspector: forward pass of a participant's model, same modes as {@link #getDecisionTrace}.
     *
     * @param adminId       the caller; must own the session
     * @param sessionId     the session
     * @param participantId a participant of the session
     * @param modelId       a version of the participant, or null
     * @param observation   feature values, or null
     * @param attemptId     attempt of a recorded step, or null
     * @param stepNo        number of the recorded step, or null
     * @return the trace
     * @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND, FORBIDDEN, PARTICIPANT_NOT_FOUND, MODEL_NOT_FOUND, ATTEMPT_NOT_FOUND, OBSERVATION_SIZE_MISMATCH, OBSERVATION_OUT_OF_RANGE
     */
    DecisionTraceResponse inspectDecisionTrace(UUID adminId, UUID sessionId, UUID participantId, UUID modelId, List<Double> observation, UUID attemptId, Integer stepNo);
}
