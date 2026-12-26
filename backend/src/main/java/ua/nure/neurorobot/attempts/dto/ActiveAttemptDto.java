package ua.nure.neurorobot.attempts.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * The RUNNING scored attempt with its last confirmed state.
 *
 * @param id required
 * @param stageNo required
 * @param attemptNo required
 * @param modelId required
 * @param stepNo Number of the last recorded step (0 before the first tick)
 * @param state required
 */
@Schema(description = "The RUNNING scored attempt with its last confirmed state.")
public record ActiveAttemptDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L) @Max(5L)
        Integer stageNo,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L) @Max(3L)
        Integer attemptNo,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID modelId,
        @Schema(description = "Number of the last recorded step (0 before the first tick).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(500L)
        Integer stepNo,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        EnvironmentStateDto state) {
}
