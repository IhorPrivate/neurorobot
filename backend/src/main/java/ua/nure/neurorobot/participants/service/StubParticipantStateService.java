package ua.nure.neurorobot.participants.service;

import java.util.UUID;
import java.util.function.Function;
import org.springframework.stereotype.Service;

/**
 * Skeleton stand-in for {@link ParticipantStateService} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/07-participants} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubParticipantStateService implements ParticipantStateService {

    @Override
    public <R> R mutate(UUID participantId, Function<PlayerContext, R> change) {
        throw new UnsupportedOperationException("ParticipantStateService.mutate is not implemented yet (feature/07-participants)");
    }

    @Override
    public void setCurrentModel(UUID participantId, UUID modelId) {
        throw new UnsupportedOperationException("ParticipantStateService.setCurrentModel is not implemented yet (feature/07-participants)");
    }

    @Override
    public void setActiveAttempt(UUID participantId, UUID attemptId) {
        throw new UnsupportedOperationException("ParticipantStateService.setActiveAttempt is not implemented yet (feature/07-participants)");
    }

    @Override
    public void setActiveTraining(UUID participantId, UUID trainingJobId) {
        throw new UnsupportedOperationException("ParticipantStateService.setActiveTraining is not implemented yet (feature/07-participants)");
    }

    @Override
    public int adjustBalance(UUID participantId, int delta) {
        throw new UnsupportedOperationException("ParticipantStateService.adjustBalance is not implemented yet (feature/07-participants)");
    }

    @Override
    public int registerAttemptStart(UUID participantId, int stageNo) {
        throw new UnsupportedOperationException("ParticipantStateService.registerAttemptStart is not implemented yet (feature/07-participants)");
    }

    @Override
    public void markStageWaiting(UUID participantId, int stageNo) {
        throw new UnsupportedOperationException("ParticipantStateService.markStageWaiting is not implemented yet (feature/07-participants)");
    }
}
