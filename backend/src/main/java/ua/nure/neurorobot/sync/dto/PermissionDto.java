package ua.nure.neurorobot.sync.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import ua.nure.neurorobot.infra.error.ProblemCode;

/**
 * Schema {@code PermissionDto} of the REST contract.
 *
 * @param allowed required
 * @param reason Why not, when {@code allowed} is false; may be null
 */
@Schema(description = "Schema `PermissionDto` of the REST contract.")
public record PermissionDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Boolean allowed,
        @Schema(description = "Why not, when `allowed` is false.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        ProblemCode reason) {
}
