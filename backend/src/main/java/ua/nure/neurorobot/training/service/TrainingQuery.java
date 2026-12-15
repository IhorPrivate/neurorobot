package ua.nure.neurorobot.training.service;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import ua.nure.neurorobot.training.dto.TrainingJobDto;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;

/** Read access to training jobs for {@code sync}. */
public interface TrainingQuery {

    /** The QUEUED, RUNNING or PAUSED job of a participant, without episodes. */
    Optional<TrainingJobDto> active(UUID participantId);

    /** The most recently finished job of a participant, without episodes. */
    Optional<TrainingJobDto> lastFinished(UUID participantId);

    /** Strategy of the participant's latest job. */
    Optional<TrainingStrategy> lastStrategy(UUID participantId);

    /** Jobs started per strategy in a session. */
    Map<TrainingStrategy, Integer> strategyCounts(UUID sessionId);

    /** COMPLETED jobs in a session. */
    int completedJobs(UUID sessionId);
}
