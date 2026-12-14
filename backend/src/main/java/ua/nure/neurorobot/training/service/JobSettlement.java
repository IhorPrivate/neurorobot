package ua.nure.neurorobot.training.service;

import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.training.dto.TrainingJobStatus;

/** The decision table of a job that stopped (plan 5.5). Pure: no clock, no database. */
public final class JobSettlement {

    private JobSettlement() {
    }

    /**
     * Applies the first matching row: (1) session over, (2) non-finite value, (3) internal error, (4) stage closed,
     * (5) all episodes done, (6) shutdown, (7) pause, (8) time budget used up.
     *
     * @param facts the facts, read under the session lock where possible
     * @return the outcome; rows 1 to 5 and 8 are final and never revert
     */
    public static JobOutcome decide(SettlementFacts facts) {
        if (facts.sessionStatus() == SessionStatus.FINISHED || facts.sessionStatus() == SessionStatus.CANCELLED) {
            return new JobOutcome(TrainingJobStatus.CANCELLED, "SESSION_FINISHED", false, false);
        }
        if (facts.error() == TrainError.NON_FINITE) {
            return new JobOutcome(TrainingJobStatus.FAILED, "NON_FINITE_VALUE", true, false);
        }
        if (facts.error() == TrainError.INTERNAL) {
            return new JobOutcome(TrainingJobStatus.FAILED, "INTERNAL", true, false);
        }
        if (facts.jobStage() != facts.sessionStage()) {
            if (facts.completed() >= 1) {
                return new JobOutcome(TrainingJobStatus.COMPLETED, null, false, true);
            }
            return new JobOutcome(TrainingJobStatus.CANCELLED, "STAGE_CLOSED", true, false);
        }
        if (facts.completed() >= facts.requested()) {
            return new JobOutcome(TrainingJobStatus.COMPLETED, null, false, true);
        }
        if (facts.stop() == StopReason.SHUTDOWN) {
            return new JobOutcome(TrainingJobStatus.QUEUED, null, false, false);
        }
        if (facts.stop() == StopReason.PAUSE) {
            TrainingJobStatus status = facts.sessionCanAdvance() ? TrainingJobStatus.QUEUED : TrainingJobStatus.PAUSED;
            return new JobOutcome(status, null, false, false);
        }
        if (facts.completed() >= 1) {
            return new JobOutcome(TrainingJobStatus.COMPLETED, null, false, true);
        }
        return new JobOutcome(TrainingJobStatus.FAILED, "TIME_LIMIT", true, false);
    }
}
