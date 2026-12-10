package ua.nure.neurorobot.attempts.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import ua.nure.neurorobot.models.dto.ModelDto;

/**
 * Complete record of an attempt. The same model, seed and world always reproduce the same steps.
 *
 * @param attempt required
 * @param model required
 * @param worldKey required
 * @param worldVersion required
 * @param environmentSeed required
 * @param environmentDigest Hash of the scored variant (scene and rules version)
 * @param tickIntervalMs required
 * @param theoreticalMinTicks required
 * @param scene World-specific render data ({@code GridScene} for robotics v1)
 * @param initialState required
 * @param steps required
 */
@Schema(description = "Complete record of an attempt. The same model, seed and world always reproduce the same steps.")
public record AttemptReplay(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        AttemptDto attempt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        ModelDto model,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 64)
        String worldKey,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 32)
        String worldVersion,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(9007199254740991L)
        Long environmentSeed,
        @Schema(description = "Hash of the scored variant (scene and rules version).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Pattern(regexp = "^[0-9a-f]{64}$")
        String environmentDigest,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(50L) @Max(2000L)
        Integer tickIntervalMs,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L) @Max(500L)
        Integer theoreticalMinTicks,
        @Schema(description = "World-specific render data (`GridScene` for robotics v1).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Map<String, Object> scene,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        EnvironmentStateDto initialState,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 500)
        List<@Valid AttemptStepDto> steps) {
}
