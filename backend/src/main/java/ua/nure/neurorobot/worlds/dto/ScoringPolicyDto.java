package ua.nure.neurorobot.worlds.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

/**
 * The public scoring formula of the world, shown to players before they compete.
 *
 * @param collisionPenalty required
 * @param dangerPenalty required
 * @param otherPenalty required
 * @param qualityWeight required
 * @param speedWeight required
 */
@Schema(description = "The public scoring formula of the world, shown to players before they compete.")
public record ScoringPolicyDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @DecimalMin("0") @DecimalMax("100")
        Double collisionPenalty,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @DecimalMin("0") @DecimalMax("100")
        Double dangerPenalty,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @DecimalMin("0") @DecimalMax("100")
        Double otherPenalty,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @DecimalMin("0") @DecimalMax("1")
        Double qualityWeight,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @DecimalMin("0") @DecimalMax("1")
        Double speedWeight) {
}
