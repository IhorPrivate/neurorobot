package ua.nure.neurorobot.scores.dto;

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
import ua.nure.neurorobot.participants.dto.AvatarDto;

/**
 * Schema {@code LeaderboardRowDto} of the REST contract.
 *
 * @param position required
 * @param participantId required
 * @param alias required
 * @param robotName required
 * @param avatar required
 * @param currentStage required
 * @param completedStages Stages with a successful attempt
 * @param overallScore Rating value, rounded half-up to 3 decimals
 * @param stageScores required
 */
@Schema(description = "Schema `LeaderboardRowDto` of the REST contract.")
public record LeaderboardRowDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L) @Max(100L)
        Integer position,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID participantId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 20)
        String alias,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 20)
        String robotName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        AvatarDto avatar,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(3L)
        Integer currentStage,
        @Schema(description = "Stages with a successful attempt.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(2L)
        Integer completedStages,
        @Schema(description = "Rating value, rounded half-up to 3 decimals.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @DecimalMin("0") @DecimalMax("100")
        BigDecimal overallScore,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 2)
        List<@Valid StageScoreDto> stageScores) {
}
