package ua.nure.neurorobot.attempts.service;

import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.attempts.model.AttemptStepId;
import ua.nure.neurorobot.attempts.repository.AttemptRepository;
import ua.nure.neurorobot.attempts.repository.AttemptStepRepository;
import ua.nure.neurorobot.models.service.AttemptStepSource;
import ua.nure.neurorobot.models.service.RecordedStep;

/** The recorded steps of attempts, for the decision trace of {@code models}. */
@Service
public class RecordedAttemptSteps implements AttemptStepSource {

    private final AttemptRepository attempts;
    private final AttemptStepRepository steps;
    private final JsonMapper json;

    RecordedAttemptSteps(AttemptRepository attempts, AttemptStepRepository steps, JsonMapper json) {
        this.attempts = attempts;
        this.steps = steps;
        this.json = json;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<RecordedStep> find(UUID participantId, UUID attemptId, int stepNo) {
        return attempts.findByIdAndParticipantId(attemptId, participantId)
                .flatMap(attempt -> steps.findById(new AttemptStepId(attemptId, stepNo))
                        .map(step -> new RecordedStep(attempt.getModelId(),
                                AttemptMapper.doubles(step.getObservation(), json))));
    }
}
