package ua.nure.neurorobot.worlds.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;

/**
 * Schema {@code StrategyViewDto} of the REST contract.
 *
 * @param strategy required
 * @param title required
 * @param description What really changes in training, in plain words
 */
@Schema(description = "Schema `StrategyViewDto` of the REST contract.")
public record StrategyViewDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        TrainingStrategy strategy,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 60)
        String title,
        @Schema(description = "What really changes in training, in plain words.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 300)
        String description) {
}
