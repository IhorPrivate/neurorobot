package ua.nure.neurorobot.attempts.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.Map;

/**
 * Schema {@code EnvironmentStateDto} of the REST contract.
 *
 * @param tick required
 * @param ended required
 * @param data World-specific state. For GRID_NAVIGATION see {@code robotics-world-v1.md} ({@code GridState})
 */
@Schema(description = "Schema `EnvironmentStateDto` of the REST contract.")
public record EnvironmentStateDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(500L)
        Integer tick,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Boolean ended,
        @Schema(description = "World-specific state. For GRID_NAVIGATION see `robotics-world-v1.md` (`GridState`).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Map<String, Object> data) {
}
