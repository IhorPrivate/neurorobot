package ua.nure.neurorobot.sync.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Schema {@code SessionTimerDto} of the REST contract.
 *
 * @param plannedDurationMs Lesson budget, 1800000 by default
 * @param elapsedMs required
 * @param effectiveElapsedMs required
 * @param pauseTotalMs Finished pauses plus the running one
 * @param remainingMs plannedDurationMs minus elapsedMs; negative when over time
 */
@Schema(description = "Schema `SessionTimerDto` of the REST contract.")
public record SessionTimerDto(
        @Schema(description = "Lesson budget, 1800000 by default.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(60000L) @Max(14400000L)
        Long plannedDurationMs,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long elapsedMs,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long effectiveElapsedMs,
        @Schema(description = "Finished pauses plus the running one.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long pauseTotalMs,
        @Schema(description = "plannedDurationMs minus elapsedMs; negative when over time.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(-14400000L) @Max(14400000L)
        Long remainingMs) {
}
