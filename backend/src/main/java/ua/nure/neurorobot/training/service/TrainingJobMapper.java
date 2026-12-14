package ua.nure.neurorobot.training.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import ua.nure.neurorobot.ai.EpisodeSummary;
import ua.nure.neurorobot.training.dto.TrainingEpisodeDto;
import ua.nure.neurorobot.training.dto.TrainingJobDto;
import ua.nure.neurorobot.training.model.TrainingEpisodeSummary;
import ua.nure.neurorobot.training.model.TrainingEpisodeSummaryId;
import ua.nure.neurorobot.training.model.TrainingJob;

/** Entity to DTO and back; pure functions. */
public final class TrainingJobMapper {

    private static final int REWARD_SCALE = 4;

    private TrainingJobMapper() {
    }

    /**
     * The job as the API shows it; the summary is computed from {@code episodes}.
     *
     * @param job             the job row
     * @param episodes        the job's episodes in order (the summary always uses them)
     * @param includeEpisodes whether the DTO carries the episode list (only {@code getTrainingJob}) or null
     */
    public static TrainingJobDto toDto(TrainingJob job, List<TrainingEpisodeDto> episodes, boolean includeEpisodes) {
        return new TrainingJobDto(
                job.getId(),
                job.getStageNo(),
                job.getPackKey(),
                job.getStrategy(),
                job.getStatus(),
                job.getRequestedEpisodes(),
                job.getCompletedEpisodes(),
                job.getCost(),
                job.getInputModelId(),
                job.getOutputModelId(),
                job.getCreatedAt(),
                job.getStartedAt(),
                job.getFinishedAt(),
                job.getErrorCode(),
                TrainingSummaries.summary(episodes),
                includeEpisodes ? List.copyOf(episodes) : null);
    }

    /** Stored rows as episode DTOs, in the order given. */
    public static List<TrainingEpisodeDto> episodes(List<TrainingEpisodeSummary> rows) {
        return rows.stream()
                .map(row -> new TrainingEpisodeDto(
                        row.getId().getEpisodeNo(), row.getTotalReward().doubleValue(), row.getSteps(), row.isSuccess()))
                .toList();
    }

    /** One trainer result as an episode DTO; {@code totalReward} is rounded to 4 decimals, HALF_EVEN, as it is stored. */
    public static TrainingEpisodeDto episode(EpisodeSummary summary) {
        return new TrainingEpisodeDto(summary.episodeNo(), round(summary.totalReward()).doubleValue(), summary.steps(), summary.success());
    }

    /** The row that stores an episode DTO. */
    public static TrainingEpisodeSummary row(UUID jobId, TrainingEpisodeDto episode, Instant recordedAt) {
        TrainingEpisodeSummary row = new TrainingEpisodeSummary();
        row.setId(new TrainingEpisodeSummaryId(jobId, episode.episodeNo()));
        row.setTotalReward(round(episode.totalReward()));
        row.setSteps(episode.steps());
        row.setSuccess(episode.success());
        row.setRecordedAt(recordedAt);
        return row;
    }

    private static BigDecimal round(double value) {
        return BigDecimal.valueOf(value).setScale(REWARD_SCALE, RoundingMode.HALF_EVEN);
    }
}
