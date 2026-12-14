package ua.nure.neurorobot.attempts.service;

import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.models.service.AttemptStepSource;
import ua.nure.neurorobot.models.service.RecordedStep;

/**
 * Stand-in for {@link AttemptStepSource}: no step is ever found.
 * Owner: feature/10-attempts replaces this stub (and deletes this class) in the commit that adds the real source.
 */
@Service
public class StubAttemptStepSource implements AttemptStepSource {

    @Override
    public Optional<RecordedStep> find(UUID participantId, UUID attemptId, int stepNo) {
        return Optional.empty();
    }
}
