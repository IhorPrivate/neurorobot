package ua.nure.neurorobot.training.service;

import java.util.UUID;
import ua.nure.neurorobot.participants.service.CommandOutcome;
import ua.nure.neurorobot.training.dto.TrainRequest;
import ua.nure.neurorobot.training.dto.TrainResponse;
import ua.nure.neurorobot.training.dto.TrainingJobDto;

/**
 * Training routes of a participant (routes of the tag Training).
 * Called by the controllers of this module only. Owner: {@code feature/11-training}.
 */
public interface TrainingService {

    /**
     * Buys a training pack and queues the job; a player command.
     *
     * @param participantId the caller
     * @param request       command id, expected state version, pack and strategy
     * @return outcome of the command pipeline (status 202)
     * @throws ua.nure.neurorobot.infra.error.ApiException INSUFFICIENT_BALANCE, PACK_NOT_AVAILABLE, PACK_LIMIT_REACHED, STRATEGY_NOT_ALLOWED, STATE_VERSION_CONFLICT, COMMAND_ID_REUSED or a guard reason
     */
    CommandOutcome<TrainResponse> startTraining(UUID participantId, TrainRequest request);

    /**
     * One own training job with its per-episode summaries.
     *
     * @param participantId the caller
     * @param jobId         the job
     * @return the job with {@code episodes}
     * @throws ua.nure.neurorobot.infra.error.ApiException TRAINING_JOB_NOT_FOUND
     */
    TrainingJobDto getTrainingJob(UUID participantId, UUID jobId);
}
