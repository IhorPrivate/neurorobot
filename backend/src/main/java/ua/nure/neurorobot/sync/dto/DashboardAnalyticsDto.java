package ua.nure.neurorobot.sync.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Schema {@code DashboardAnalyticsDto} of the REST contract.
 *
 * @param participantCount required
 * @param onlineCount required
 * @param readyCount Participants with status READY (lobby)
 * @param waitingCount Participants whose current stage is WAITING
 * @param stage1SuccessCount Participants with a successful attempt at stage 1
 * @param stage2SuccessCount required
 * @param stageSuccessCounts Participants with a successful attempt per level, in level order (index 0 is level 1),
 *                           one entry per level of the session's world. The first two entries equal
 *                           {@code stage1SuccessCount} and {@code stage2SuccessCount}
 * @param attemptsTotal required
 * @param attemptsSuccessful required
 * @param collisionsTotal required
 * @param dangerousDecisionsTotal required
 * @param otherMistakesTotal required
 * @param trainingJobsCompleted required
 * @param strategyCounts required
 */
@Schema(description = "Schema `DashboardAnalyticsDto` of the REST contract.")
public record DashboardAnalyticsDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(100L)
        Integer participantCount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(100L)
        Integer onlineCount,
        @Schema(description = "Participants with status READY (lobby).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(100L)
        Integer readyCount,
        @Schema(description = "Participants whose current stage is WAITING.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(100L)
        Integer waitingCount,
        @Schema(description = "Participants with a successful attempt at stage 1.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(100L)
        Integer stage1SuccessCount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(100L)
        Integer stage2SuccessCount,
        @Schema(description = "Participants with a successful attempt per level, in level order (index 0 is level 1), one entry per level of the session's world. The first two entries equal `stage1SuccessCount` and `stage2SuccessCount`.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 2, max = 5)
        @com.fasterxml.jackson.annotation.JsonIgnore List<@Min(0L) @Max(100L) Integer> stageSuccessCounts, // SABOTAGE I09
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Integer attemptsTotal,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Integer attemptsSuccessful,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Integer collisionsTotal,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Integer dangerousDecisionsTotal,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Integer otherMistakesTotal,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Integer trainingJobsCompleted,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        StrategyCountsDto strategyCounts) {
}
