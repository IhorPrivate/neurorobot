package ua.nure.neurorobot.training.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;

/**
 * Schema {@code TrainingJobDto} of the REST contract.
 *
 * @param id required
 * @param stageNo required
 * @param packKey required
 * @param strategy required
 * @param status required
 * @param requestedEpisodes required
 * @param completedEpisodes required
 * @param cost required
 * @param inputModelId required
 * @param outputModelId The TRAINED model version, once COMPLETED; may be null
 * @param createdAt required
 * @param startedAt required; may be null
 * @param finishedAt required; may be null
 * @param errorCode For FAILED or CANCELLED: {@code TIME_LIMIT}, {@code NON_FINITE_VALUE}, {@code STAGE_CLOSED}, {@code SESSION_FINISHED}, {@code INTERNAL}; may be null
 * @param summary required
 * @param episodes Per-episode results; returned only by {@code getTrainingJob}; may be null
 */
@Schema(description = "Schema `TrainingJobDto` of the REST contract.")
public record TrainingJobDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L) @Max(5L)
        Integer stageNo,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 80)
        String packKey,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        TrainingStrategy strategy,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        TrainingJobStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L) @Max(500L)
        Integer requestedEpisodes,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(500L)
        Integer completedEpisodes,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(100000L)
        Integer cost,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID inputModelId,
        @Schema(description = "The TRAINED model version, once COMPLETED.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        UUID outputModelId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Instant createdAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        Instant startedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        Instant finishedAt,
        @Schema(description = "For FAILED or CANCELLED: `TIME_LIMIT`, `NON_FINITE_VALUE`, `STAGE_CLOSED`, `SESSION_FINISHED`, `INTERNAL`.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        @Size(max = 80)
        String errorCode,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        TrainingSummaryDto summary,
        @Schema(description = "Per-episode results; returned only by `getTrainingJob`.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Size(max = 500)
        List<@Valid TrainingEpisodeDto> episodes) {
}
