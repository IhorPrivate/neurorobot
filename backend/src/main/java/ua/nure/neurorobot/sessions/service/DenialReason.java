package ua.nure.neurorobot.sessions.service;

/**
 * Why a guard refuses. Each value is also a {@code ProblemCode} with the same name
 * (409 for state conflicts, 422 for rule violations, see architecture section b.6).
 */
public enum DenialReason {
    SESSION_NOT_JOINABLE,
    SESSION_FULL,
    SESSION_NOT_ACTIVE,
    SESSION_PAUSED,
    SESSION_FINISHED,
    STAGE_NOT_OPEN,
    ATTEMPT_RUNNING,
    TRAINING_ACTIVE,
    ATTEMPT_LIMIT_REACHED,
    NO_MODEL,
    WEIGHT_NOT_EDITABLE
}
