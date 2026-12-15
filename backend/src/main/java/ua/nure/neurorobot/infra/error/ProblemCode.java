package ua.nure.neurorobot.infra.error;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Machine-readable error code of a problem-details answer. The HTTP status of each code is fixed
 * (architecture section b.6).
 */
@Schema(description = "Machine-readable error code; the HTTP status of each code is fixed (see the table in `docs/architecture.md`).")
public enum ProblemCode {
    VALIDATION_FAILED(400),
    MALFORMED_REQUEST(400),
    UNAUTHENTICATED(401),
    INVALID_CREDENTIALS(401),
    RECOVERY_FAILED(401),
    SCREEN_TOKEN_INVALID(401),
    FORBIDDEN(403),
    CSRF_INVALID(403),
    SESSION_NOT_FOUND(404),
    PARTICIPANT_NOT_FOUND(404),
    MODEL_NOT_FOUND(404),
    ATTEMPT_NOT_FOUND(404),
    TRAINING_JOB_NOT_FOUND(404),
    WORLD_NOT_FOUND(404),
    STATE_VERSION_CONFLICT(409),
    COMMAND_ID_REUSED(409),
    ILLEGAL_TRANSITION(409),
    ACTIVE_SESSION_EXISTS(409),
    ALIAS_TAKEN(409),
    SESSION_NOT_JOINABLE(409),
    SESSION_NOT_IN_LOBBY(409),
    SESSION_NOT_ACTIVE(409),
    SESSION_PAUSED(409),
    SESSION_FINISHED(409),
    STAGE_NOT_OPEN(409),
    ATTEMPT_RUNNING(409),
    TRAINING_ACTIVE(409),
    ATTEMPT_LIMIT_REACHED(422),
    NO_MODEL(422),
    INSUFFICIENT_BALANCE(422),
    ARCHITECTURE_NOT_ALLOWED(422),
    WEIGHT_NOT_EDITABLE(422),
    WEIGHT_INDEX_OUT_OF_RANGE(422),
    MODEL_VERSION_LIMIT(422),
    ROLLBACK_TARGET_INVALID(422),
    OBSERVATION_SIZE_MISMATCH(422),
    OBSERVATION_OUT_OF_RANGE(422),
    PACK_NOT_AVAILABLE(422),
    PACK_LIMIT_REACHED(422),
    STRATEGY_NOT_ALLOWED(422),
    UPGRADE_NOT_AVAILABLE(422),
    UPGRADE_ALREADY_OWNED(422),
    ALIAS_REJECTED(422),
    SESSION_FULL(422),
    WORLD_NOT_ACTIVE(422),
    RATE_LIMITED(429),
    INTERNAL_ERROR(500);

    private final int httpStatus;

    ProblemCode(int httpStatus) {
        this.httpStatus = httpStatus;
    }

    /**
     * HTTP status this code is always answered with.
     *
     * @return a status between 400 and 599
     */
    public int httpStatus() {
        return httpStatus;
    }
}
