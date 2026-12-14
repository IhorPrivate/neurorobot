package ua.nure.neurorobot.training.service;

import ua.nure.neurorobot.training.dto.TrainingJobStatus;

/**
 * What happens to a job.
 *
 * @param status      new status of the job
 * @param errorCode   {@code error_code} to store, or null
 * @param refund      true when the price goes back to the participant
 * @param appendModel true when the stored checkpoint becomes a TRAINED model version
 */
public record JobOutcome(TrainingJobStatus status, String errorCode, boolean refund, boolean appendModel) {

    /**
     * Whether the job ends with this outcome.
     *
     * @return true for COMPLETED, FAILED and CANCELLED; false for QUEUED and PAUSED
     */
    public boolean isFinal() {
        return status == TrainingJobStatus.COMPLETED
                || status == TrainingJobStatus.FAILED
                || status == TrainingJobStatus.CANCELLED;
    }
}
