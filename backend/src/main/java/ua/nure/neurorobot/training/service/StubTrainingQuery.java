package ua.nure.neurorobot.training.service;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.training.dto.TrainingJobDto;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;

/**
 * Skeleton stand-in for {@link TrainingQuery} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/11-training} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubTrainingQuery implements TrainingQuery {

    @Override
    public Optional<TrainingJobDto> active(UUID participantId) {
        return Optional.empty();
    }

    @Override
    public Optional<TrainingJobDto> lastFinished(UUID participantId) {
        return Optional.empty();
    }

    @Override
    public Optional<TrainingStrategy> lastStrategy(UUID participantId) {
        return Optional.empty();
    }

    @Override
    public Map<TrainingStrategy, Integer> strategyCounts(UUID sessionId) {
        return Map.of();
    }

    @Override
    public int completedJobs(UUID sessionId) {
        throw new UnsupportedOperationException("TrainingQuery.completedJobs is not implemented yet (feature/11-training)");
    }
}
