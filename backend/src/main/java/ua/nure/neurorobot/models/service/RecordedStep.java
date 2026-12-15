package ua.nure.neurorobot.models.service;

import java.util.List;
import java.util.UUID;

/**
 * One recorded attempt step as the trace needs it.
 *
 * @param modelId     the model frozen for the attempt
 * @param observation the observation vector in the key order of that model
 */
public record RecordedStep(UUID modelId, List<Double> observation) {

    /** Copies the observation so the record stays immutable. */
    public RecordedStep {
        observation = List.copyOf(observation);
    }
}
