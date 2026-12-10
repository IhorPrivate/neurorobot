package ua.nure.neurorobot.training.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;

/**
 * Honest aggregate of the episodes done so far; no improvement is implied.
 *
 * @param meanReward Null before the first episode; may be null
 * @param successRate required; may be null
 * @param firstQuarterSuccessRate required; may be null
 * @param lastQuarterSuccessRate required; may be null
 * @param meanSteps required; may be null
 */
@Schema(description = "Honest aggregate of the episodes done so far; no improvement is implied.")
public record TrainingSummaryDto(
        @Schema(description = "Null before the first episode.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        Double meanReward,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        @DecimalMin("0") @DecimalMax("1")
        Double successRate,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        @DecimalMin("0") @DecimalMax("1")
        Double firstQuarterSuccessRate,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        @DecimalMin("0") @DecimalMax("1")
        Double lastQuarterSuccessRate,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        @DecimalMin("0")
        Double meanSteps) {
}
