package ua.nure.neurorobot.models.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Schema {@code ModelCommandResponse} of the REST contract.
 *
 * @param stateVersion Monotonic version of a mutable state (session or participant)
 * @param model required
 */
@Schema(description = "Schema `ModelCommandResponse` of the REST contract.")
public record ModelCommandResponse(
        @Schema(description = "Monotonic version of a mutable state (session or participant).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long stateVersion,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        ModelDto model) {
}
