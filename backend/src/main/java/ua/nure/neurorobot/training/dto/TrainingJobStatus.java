package ua.nure.neurorobot.training.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Values of the schema {@code TrainingJobStatus} of the REST contract. */
@Schema(description = "Values of the schema `TrainingJobStatus` of the REST contract.")
public enum TrainingJobStatus {
    QUEUED,
    RUNNING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}
