package ua.nure.neurorobot.sessions.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Values of the schema {@code SessionStatus} of the REST contract. */
@Schema(description = "Values of the schema `SessionStatus` of the REST contract.")
public enum SessionStatus {
    LOBBY,
    ACTIVE,
    FINISHED,
    CANCELLED
}
