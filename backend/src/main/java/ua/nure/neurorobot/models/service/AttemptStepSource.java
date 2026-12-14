package ua.nure.neurorobot.models.service;

import java.util.Optional;
import java.util.UUID;

/**
 * SPI of {@code models} for the decision trace of a recorded attempt step; {@code attempts} implements it so that
 * {@code models} never depends on {@code attempts}. Owner: {@code feature/08-models}.
 */
public interface AttemptStepSource {

    /**
     * Finds one recorded step.
     *
     * @param participantId the caller
     * @param attemptId     the attempt
     * @param stepNo        1-based step number
     * @return empty when the attempt or step does not exist or the attempt belongs to another participant
     */
    Optional<RecordedStep> find(UUID participantId, UUID attemptId, int stepNo);
}
