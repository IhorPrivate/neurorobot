package ua.nure.neurorobot.sync.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import ua.nure.neurorobot.participants.dto.ParticipantDto;
import ua.nure.neurorobot.participants.dto.StageProgressDto;
import ua.nure.neurorobot.scores.dto.StageScoreDto;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;

/**
 * Schema {@code DashboardParticipantDto} of the REST contract.
 *
 * @param participant required
 * @param stage required
 * @param stages required
 * @param walletBalance required
 * @param currentModelId required
 * @param currentModelRevision required
 * @param hiddenLayerSizes required
 * @param activeAttemptId required; may be null
 * @param activeTrainingJobId required; may be null
 * @param lastStrategy Strategy of the participant's latest training job; may be null
 * @param stageScores required
 * @param overallScore Rating value, rounded half-up to 3 decimals
 */
@Schema(description = "Schema `DashboardParticipantDto` of the REST contract.")
public record DashboardParticipantDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        ParticipantDto participant,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(3L)
        Integer stage,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 2, max = 2)
        List<@Valid StageProgressDto> stages,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(1000000L)
        Integer walletBalance,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID currentModelId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L)
        Integer currentModelRevision,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 4)
        List<@Min(1L) @Max(16L) Integer> hiddenLayerSizes,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        UUID activeAttemptId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        UUID activeTrainingJobId,
        @Schema(description = "Strategy of the participant's latest training job.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        TrainingStrategy lastStrategy,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 2)
        List<@Valid StageScoreDto> stageScores,
        @Schema(description = "Rating value, rounded half-up to 3 decimals.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @DecimalMin("0") @DecimalMax("100")
        BigDecimal overallScore) {
}
