package ua.nure.neurorobot.attempts.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.attempts.dto.AttemptListResponse;
import ua.nure.neurorobot.attempts.dto.AttemptReplay;
import ua.nure.neurorobot.attempts.dto.StartAttemptRequest;
import ua.nure.neurorobot.attempts.dto.StartAttemptResponse;
import ua.nure.neurorobot.participants.service.CommandOutcome;

/**
 * Skeleton stand-in for {@link AttemptService} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/10-attempts} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubAttemptService implements AttemptService {

    @Override
    public CommandOutcome<StartAttemptResponse> startAttempt(UUID participantId, StartAttemptRequest request) {
        throw new UnsupportedOperationException("AttemptService.startAttempt is not implemented yet (feature/10-attempts)");
    }

    @Override
    public AttemptListResponse listAttempts(UUID participantId, Integer stage) {
        throw new UnsupportedOperationException("AttemptService.listAttempts is not implemented yet (feature/10-attempts)");
    }

    @Override
    public AttemptReplay getAttemptReplay(UUID participantId, UUID attemptId) {
        throw new UnsupportedOperationException("AttemptService.getAttemptReplay is not implemented yet (feature/10-attempts)");
    }

    @Override
    public AttemptListResponse inspectAttempts(UUID adminId, UUID sessionId, UUID participantId, Integer stage) {
        throw new UnsupportedOperationException("AttemptService.inspectAttempts is not implemented yet (feature/10-attempts)");
    }

    @Override
    public AttemptReplay inspectAttemptReplay(UUID adminId, UUID sessionId, UUID participantId, UUID attemptId) {
        throw new UnsupportedOperationException("AttemptService.inspectAttemptReplay is not implemented yet (feature/10-attempts)");
    }
}
