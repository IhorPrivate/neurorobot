package ua.nure.neurorobot.models.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Values of the schema {@code ModelOrigin} of the REST contract. */
@Schema(description = "Values of the schema `ModelOrigin` of the REST contract.")
public enum ModelOrigin {
    INITIAL,
    ARCHITECTURE,
    MANUAL_WEIGHTS,
    TRAINED,
    ROLLBACK,
    UPGRADE
}
