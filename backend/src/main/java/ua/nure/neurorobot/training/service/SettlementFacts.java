package ua.nure.neurorobot.training.service;

import ua.nure.neurorobot.sessions.dto.SessionStatus;

/**
 * Everything {@link JobSettlement#decide} looks at.
 *
 * @param sessionStatus     status of the session
 * @param sessionStage      stage the session is in
 * @param sessionCanAdvance true when the session is ACTIVE and not paused
 * @param jobStage          stage the job trains for
 * @param requested         episodes the pack pays for
 * @param completed         episodes in the stored checkpoint
 * @param stop              strongest stop request seen by the worker
 * @param error             failure of the last {@code train} call
 */
public record SettlementFacts(
        SessionStatus sessionStatus,
        int sessionStage,
        boolean sessionCanAdvance,
        int jobStage,
        int requested,
        int completed,
        StopReason stop,
        TrainError error) {
}
