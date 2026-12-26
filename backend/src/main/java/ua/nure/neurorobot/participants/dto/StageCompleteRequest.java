package ua.nure.neurorobot.participants.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * Schema {@code StageCompleteRequest} of the REST contract.
 *
 * @param commandId required
 * @param expectedStateVersion Monotonic version of a mutable state (session or participant)
 * @param stage Must be the participant's current stage
 */
@Schema(description = "Schema `StageCompleteRequest` of the REST contract.")
public record StageCompleteRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID commandId,
        @Schema(description = "Monotonic version of a mutable state (session or participant).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long expectedStateVersion,
        @Schema(description = "Must be the participant's current stage.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L) @Max(5L)
        Integer stage) {
}
