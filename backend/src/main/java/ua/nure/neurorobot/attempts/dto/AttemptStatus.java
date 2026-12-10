package ua.nure.neurorobot.attempts.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Values of the schema {@code AttemptStatus} of the REST contract. */
@Schema(description = "Values of the schema `AttemptStatus` of the REST contract.")
public enum AttemptStatus {
    RUNNING,
    SUCCESS,
    FAILURE,
    ABORTED
}
