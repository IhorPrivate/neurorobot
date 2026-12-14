package ua.nure.neurorobot.training.service;

/** Answer of {@link JobStore#settleNonFinal}. */
public enum SettleResult {
    /** The job went back to QUEUED or PAUSED. */
    WRITTEN,
    /** With the fresh session state the job ends: the caller must finalise it. */
    NEEDS_FINAL,
    /** The job row is gone or no longer RUNNING; nothing to do. */
    GONE
}
