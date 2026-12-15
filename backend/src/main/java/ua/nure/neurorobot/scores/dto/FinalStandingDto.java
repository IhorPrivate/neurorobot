package ua.nure.neurorobot.scores.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Schema {@code FinalStandingDto} of the REST contract.
 *
 * @param participantCount required
 * @param overallPosition required
 * @param qualityPosition required; may be null
 * @param speedPosition required; may be null
 */
@Schema(description = "Schema `FinalStandingDto` of the REST contract.")
public record FinalStandingDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L) @Max(100L)
        Integer participantCount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L) @Max(100L)
        Integer overallPosition,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        @Min(1L) @Max(100L)
        Integer qualityPosition,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        @Min(1L) @Max(100L)
        Integer speedPosition) {
}
