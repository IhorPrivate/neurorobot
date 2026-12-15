package ua.nure.neurorobot.training.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Schema {@code TrainingEpisodeDto} of the REST contract.
 *
 * @param episodeNo required
 * @param totalReward required
 * @param steps required
 * @param success required
 */
@Schema(description = "Schema `TrainingEpisodeDto` of the REST contract.")
public record TrainingEpisodeDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L) @Max(500L)
        Integer episodeNo,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Double totalReward,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(500L)
        Integer steps,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Boolean success) {
}
