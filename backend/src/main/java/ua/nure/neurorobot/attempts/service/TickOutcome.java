package ua.nure.neurorobot.attempts.service;

/** Result of one tick transaction. */
enum TickOutcome {
    /** A step was recorded and the run goes on. */
    CONTINUE,
    /** The run ended and was settled. */
    FINISHED,
    /** The session cannot advance now (paused or not active): nothing was written. */
    FROZEN,
    /** The attempt or the session is gone, or the attempt is no longer RUNNING. */
    STOPPED
}
