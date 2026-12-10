package ua.nure.neurorobot.sync.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Schema {@code DashboardAnalyticsDto} of the REST contract.
 *
 * @param participantCount required
 * @param onlineCount required
 * @param readyCount Participants with status READY (lobby)
 * @param waitingCount Participants whose current stage is WAITING
 * @param stage1SuccessCount Participants with a successful attempt at stage 1
 * @param stage2SuccessCount required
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
