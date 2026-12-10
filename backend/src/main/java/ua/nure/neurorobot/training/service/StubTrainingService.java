package ua.nure.neurorobot.training.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.participants.service.CommandOutcome;
import ua.nure.neurorobot.training.dto.TrainRequest;
import ua.nure.neurorobot.training.dto.TrainResponse;
import ua.nure.neurorobot.training.dto.TrainingJobDto;

/**
 * Skeleton stand-in for {@link TrainingService} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/11-training} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubTrainingService implements TrainingService {

    @Override
    public CommandOutcome<TrainResponse> startTraining(UUID participantId, TrainRequest request) {
        throw new UnsupportedOperationException("TrainingService.startTraining is not implemented yet (feature/11-training)");
    }

    @Override
    public TrainingJobDto getTrainingJob(UUID participantId, UUID jobId) {
        throw new UnsupportedOperationException("TrainingService.getTrainingJob is not implemented yet (feature/11-training)");
    }
}
