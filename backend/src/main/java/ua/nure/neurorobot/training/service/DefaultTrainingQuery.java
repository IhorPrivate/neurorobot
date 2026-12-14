package ua.nure.neurorobot.training.service;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.training.dto.TrainingEpisodeDto;
import ua.nure.neurorobot.training.dto.TrainingJobDto;
import ua.nure.neurorobot.training.dto.TrainingJobStatus;
import ua.nure.neurorobot.training.model.TrainingJob;
import ua.nure.neurorobot.training.repository.StrategyCount;
import ua.nure.neurorobot.training.repository.TrainingEpisodeSummaryRepository;
import ua.nure.neurorobot.training.repository.TrainingJobRepository;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;

/** Read access to training jobs for {@code sync}; jobs come without episode lists, summaries from the stored episode rows. */
@Service
public class DefaultTrainingQuery implements TrainingQuery {

    private static final List<TrainingJobStatus> UNFINISHED =
            List.of(TrainingJobStatus.QUEUED, TrainingJobStatus.RUNNING, TrainingJobStatus.PAUSED);
    private static final List<TrainingJobStatus> FINISHED =
            List.of(TrainingJobStatus.COMPLETED, TrainingJobStatus.FAILED, TrainingJobStatus.CANCELLED);

    private final TrainingJobRepository jobs;
    private final TrainingEpisodeSummaryRepository episodes;
    private final ParticipantDirectory directory;

    /**
     * @param jobs      job rows
     * @param episodes  episode rows
     * @param directory participants of a session
     */
    DefaultTrainingQuery(TrainingJobRepository jobs, TrainingEpisodeSummaryRepository episodes, ParticipantDirectory directory) {
        this.jobs = jobs;
        this.episodes = episodes;
        this.directory = directory;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TrainingJobDto> active(UUID participantId) {
        return jobs.findFirstByParticipantIdAndStatusIn(participantId, UNFINISHED).map(this::withoutEpisodes);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TrainingJobDto> lastFinished(UUID participantId) {
        return jobs.findFirstByParticipantIdAndStatusInOrderByFinishedAtDescIdDesc(participantId, FINISHED)
                .map(this::withoutEpisodes);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TrainingStrategy> lastStrategy(UUID participantId) {
        return jobs.findFirstByParticipantIdOrderByCreatedAtDescIdDesc(participantId).map(TrainingJob::getStrategy);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<TrainingStrategy, Integer> strategyCounts(UUID sessionId) {
        Map<TrainingStrategy, Integer> counts = new EnumMap<>(TrainingStrategy.class);
        List<UUID> participants = directory.idsBySession(sessionId);
        if (participants.isEmpty()) {
            return counts;
        }
        for (StrategyCount row : jobs.countStrategies(participants)) {
            counts.put(row.strategy(), Math.toIntExact(row.count()));
        }
        return counts;
    }

    @Override
    @Transactional(readOnly = true)
    public int completedJobs(UUID sessionId) {
        List<UUID> participants = directory.idsBySession(sessionId);
        if (participants.isEmpty()) {
            return 0;
        }
        return Math.toIntExact(jobs.countByParticipantIdInAndStatus(participants, TrainingJobStatus.COMPLETED));
    }

    private TrainingJobDto withoutEpisodes(TrainingJob job) {
        List<TrainingEpisodeDto> done = TrainingJobMapper.episodes(episodes.findByIdJobIdOrderByIdEpisodeNoAsc(job.getId()));
        return TrainingJobMapper.toDto(job, done, false);
    }
}
