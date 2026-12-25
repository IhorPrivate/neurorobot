package ua.nure.neurorobot.scores.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * The one best successful attempt of a stage; quality and speed come from the same attempt.
 *
 * @param stageNo required
 * @param attemptId required
 * @param attemptNo required
 * @param quality Rating value, rounded half-up to 3 decimals
 * @param speed Rating value, rounded half-up to 3 decimals
 * @param combined Rating value, rounded half-up to 3 decimals
 * @param simulatedTicks required
 */
@Schema(description = "The one best successful attempt of a stage; quality and speed come from the same attempt.")
public record StageScoreDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L) @Max(5L)
        Integer stageNo,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID attemptId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L) @Max(3L)
        Integer attemptNo,
        @Schema(description = "Rating value, rounded half-up to 3 decimals.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @DecimalMin("0") @DecimalMax("100")
        BigDecimal quality,
        @Schema(description = "Rating value, rounded half-up to 3 decimals.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @DecimalMin("0") @DecimalMax("100")
        BigDecimal speed,
        @Schema(description = "Rating value, rounded half-up to 3 decimals.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @DecimalMin("0") @DecimalMax("100")
        BigDecimal combined,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L) @Max(500L)
        Integer simulatedTicks) {
}
