package ua.nure.neurorobot.attempts.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * One scored attempt. Scores are computed by the server only.
 *
 * @param id required
 * @param stageNo required
 * @param attemptNo required
 * @param modelId required
 * @param modelRevision required
 * @param status required
 * @param endReason required; may be null
 * @param startedAt required
 * @param finishedAt required; may be null
 * @param steps Steps recorded so far
 * @param simulatedTicks Game ticks of the finished run; the basis of speed; may be null
 * @param mistakes collisions + dangerousDecisions + otherMistakes
 * @param collisions required
 * @param dangerousDecisions required
 * @param otherMistakes required
 * @param bonusesCollected required
 * @param qualityScore Null unless SUCCESS; may be null
 * @param speedScore Null unless SUCCESS; may be null
 * @param combinedScore SUCCESS - 0.5 quality + 0.5 speed. FAILURE - 0. RUNNING and ABORTED - null; may be null
 * @param rewardSum Sum of the neutral training reward along the run; diagnostic only, not a score
 * @param coinsEarned Currency granted for this attempt
 * @param best This attempt is the participant's best of its stage
 */
@Schema(description = "One scored attempt. Scores are computed by the server only.")
public record AttemptDto(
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
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L)
        Integer modelRevision,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        AttemptStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        AttemptEndReason endReason,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Instant startedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        Instant finishedAt,
        @Schema(description = "Steps recorded so far.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(500L)
        Integer steps,
        @Schema(description = "Game ticks of the finished run; the basis of speed.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        @Min(0L) @Max(500L)
        Integer simulatedTicks,
        @Schema(description = "collisions + dangerousDecisions + otherMistakes.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Integer mistakes,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Integer collisions,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Integer dangerousDecisions,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Integer otherMistakes,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Integer bonusesCollected,
        @Schema(description = "Null unless SUCCESS.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        @DecimalMin("0") @DecimalMax("100")
        BigDecimal qualityScore,
        @Schema(description = "Null unless SUCCESS.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        @DecimalMin("0") @DecimalMax("100")
        BigDecimal speedScore,
        @Schema(description = "SUCCESS - 0.5 quality + 0.5 speed. FAILURE - 0. RUNNING and ABORTED - null.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        @DecimalMin("0") @DecimalMax("100")
        BigDecimal combinedScore,
        @Schema(description = "Sum of the neutral training reward along the run; diagnostic only, not a score.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Double rewardSum,
        @Schema(description = "Currency granted for this attempt.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(100000L)
        Integer coinsEarned,
        @Schema(description = "This attempt is the participant's best of its stage.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Boolean best) {
}
