package ua.nure.neurorobot.models.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * Schema {@code RollbackRequest} of the REST contract.
 *
 * @param commandId required
 * @param expectedStateVersion Monotonic version of a mutable state (session or participant)
 * @param modelId An earlier version of the same participant
 */
@Schema(description = "Schema `RollbackRequest` of the REST contract.")
public record RollbackRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID commandId,
        @Schema(description = "Monotonic version of a mutable state (session or participant).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long expectedStateVersion,
        @Schema(description = "An earlier version of the same participant.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID modelId) {
}
