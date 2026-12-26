package ua.nure.neurorobot.worlds.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;

/**
 * Schema {@code WorldLevelViewDto} of the REST contract.
 *
 * @param stageNo required
 * @param name required
 * @param maxAttempts required
 * @param tickLimit required
 * @param tickIntervalMs Server pace of a scored run
 * @param baseObservationKeys required
 * @param allowedArchitectures required
 * @param weightsEditable Whether {@code patchWeights} is allowed at this stage
 * @param allowedStrategies required
 * @param theoreticalMinTicks Denominator of the speed score for this level's scored variant
 * @param scene World-specific render data of the scored variant. For GRID_NAVIGATION see {@code robotics-world-v1.md} ({@code GridScene})
 */
@Schema(description = "Schema `WorldLevelViewDto` of the REST contract.")
public record WorldLevelViewDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L) @Max(5L)
        Integer stageNo,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 60)
        String name,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L) @Max(3L)
        Integer maxAttempts,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L) @Max(500L)
        Integer tickLimit,
        @Schema(description = "Server pace of a scored run.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(50L) @Max(2000L)
        Integer tickIntervalMs,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 1, max = 16)
        List<@Size(max = 40) String> baseObservationKeys,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 1, max = 8)
        List<@Valid ArchitectureOptionDto> allowedArchitectures,
        @Schema(description = "Whether `patchWeights` is allowed at this stage.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Boolean weightsEditable,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 1, max = 3)
        List<TrainingStrategy> allowedStrategies,
        @Schema(description = "Denominator of the speed score for this level's scored variant.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L) @Max(500L)
        Integer theoreticalMinTicks,
        @Schema(description = "World-specific render data of the scored variant. For GRID_NAVIGATION see `robotics-world-v1.md` (`GridScene`).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Map<String, Object> scene) {
}
