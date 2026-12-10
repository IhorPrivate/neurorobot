package ua.nure.neurorobot.training.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.UUID;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;

/**
 * Schema {@code TrainRequest} of the REST contract.
 *
 * @param commandId required
 * @param expectedStateVersion Monotonic version of a mutable state (session or participant)
 * @param packKey A shop item of kind TRAINING_PACK available at the current stage
 * @param strategy required
 */
@Schema(description = "Schema `TrainRequest` of the REST contract.")
public record TrainRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID commandId,
        @Schema(description = "Monotonic version of a mutable state (session or participant).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long expectedStateVersion,
        @Schema(description = "A shop item of kind TRAINING_PACK available at the current stage.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Pattern(regexp = "^[a-z][a-z0-9._-]{1,79}$")
        String packKey,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        TrainingStrategy strategy) {
}
