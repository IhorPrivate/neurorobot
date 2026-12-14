package ua.nure.neurorobot.training.service;

/** Why a running job is asked to stop after its current episode. A later constant is stronger than an earlier one. */
public enum StopReason {
    /** No stop requested. */
    NONE,
    /** The session is paused. */
    PAUSE,
    /** The application shuts down. */
    SHUTDOWN,
    /** The teacher closed the stage the job trains for. */
    STAGE_CLOSED,
    /** The session finished or was cancelled. */
    SESSION_ENDED
}
