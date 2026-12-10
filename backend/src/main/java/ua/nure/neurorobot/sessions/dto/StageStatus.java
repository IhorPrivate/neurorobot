package ua.nure.neurorobot.sessions.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Values of the schema {@code StageStatus} of the REST contract. */
@Schema(description = "Values of the schema `StageStatus` of the REST contract.")
public enum StageStatus {
    LOCKED,
    OPEN,
    WAITING,
    CLOSED
}
