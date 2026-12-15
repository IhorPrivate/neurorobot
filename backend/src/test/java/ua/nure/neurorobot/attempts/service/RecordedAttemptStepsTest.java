package ua.nure.neurorobot.attempts.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.attempts.model.Attempt;
import ua.nure.neurorobot.attempts.model.AttemptStep;
import ua.nure.neurorobot.attempts.model.AttemptStepId;
import ua.nure.neurorobot.attempts.repository.AttemptRepository;
import ua.nure.neurorobot.attempts.repository.AttemptStepRepository;
import ua.nure.neurorobot.models.service.RecordedStep;

/** Row T34: the SPI of models over the recorded steps. */
class RecordedAttemptStepsTest {

    private final AttemptRepository attempts = mock(AttemptRepository.class);
    private final AttemptStepRepository steps = mock(AttemptStepRepository.class);
    private final JsonMapper json = JsonMapper.builder().build();
    private final RecordedAttemptSteps source = new RecordedAttemptSteps(attempts, steps, json);

    @Test
    @DisplayName("T34 a recorded step gives the model id and the observation; an unknown step, unknown attempt or foreign attempt gives empty")
    void find_returnsTheStepOfTheOwnAttemptOnly() {
        // red when the participant is ignored (a foreign attempt would be found through findById)
        UUID owner = UUID.randomUUID();
        UUID stranger = UUID.randomUUID();
        UUID modelId = UUID.randomUUID();
        UUID attemptId = UUID.randomUUID();
        Attempt attempt = AttemptTestData.attempt(attemptId, owner, 1, 1);
        attempt.setModelId(modelId);
        AttemptStep row = new AttemptStep();
        row.setId(new AttemptStepId(attemptId, 2));
        row.setObservation(json.valueToTree(new double[] {1.0, 0.0, 0.5, 0.25}));
        when(attempts.findByIdAndParticipantId(attemptId, owner)).thenReturn(Optional.of(attempt));
        when(attempts.findById(attemptId)).thenReturn(Optional.of(attempt));
        when(attempts.findByIdAndParticipantId(attemptId, stranger)).thenReturn(Optional.empty());
        when(steps.findById(new AttemptStepId(attemptId, 2))).thenReturn(Optional.of(row));
        when(steps.findById(new AttemptStepId(attemptId, 99))).thenReturn(Optional.empty());

        assertThat(source.find(owner, attemptId, 2)).contains(new RecordedStep(modelId, List.of(1.0, 0.0, 0.5, 0.25)));
        assertThat(source.find(owner, attemptId, 99)).isEmpty();
        assertThat(source.find(stranger, attemptId, 2)).isEmpty();
        assertThat(source.find(owner, UUID.randomUUID(), 2)).isEmpty();
    }
}
