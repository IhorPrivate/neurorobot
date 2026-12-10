package ua.nure.neurorobot.participants.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.participants.dto.HeartbeatResponse;
import ua.nure.neurorobot.participants.dto.JoinRequest;
import ua.nure.neurorobot.participants.dto.ParticipantCommandResponse;
import ua.nure.neurorobot.participants.dto.ReadyRequest;
import ua.nure.neurorobot.participants.dto.RecoverRequest;
import ua.nure.neurorobot.participants.dto.SessionLookupResponse;
import ua.nure.neurorobot.participants.dto.StageCompleteRequest;

/**
 * Skeleton stand-in for {@link ParticipantService} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/07-participants} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubParticipantService implements ParticipantService {

    @Override
    public SessionLookupResponse lookupSessionByCode(String code) {
        throw new UnsupportedOperationException("ParticipantService.lookupSessionByCode is not implemented yet (feature/07-participants)");
    }

    @Override
    public JoinResult joinSession(JoinRequest request) {
        throw new UnsupportedOperationException("ParticipantService.joinSession is not implemented yet (feature/07-participants)");
    }

    @Override
    public RecoverResult recoverParticipant(RecoverRequest request) {
        throw new UnsupportedOperationException("ParticipantService.recoverParticipant is not implemented yet (feature/07-participants)");
    }

    @Override
    public CommandOutcome<ParticipantCommandResponse> setReady(UUID participantId, ReadyRequest request) {
        throw new UnsupportedOperationException("ParticipantService.setReady is not implemented yet (feature/07-participants)");
    }

    @Override
    public HeartbeatResponse heartbeat(UUID participantId) {
        throw new UnsupportedOperationException("ParticipantService.heartbeat is not implemented yet (feature/07-participants)");
    }

    @Override
    public CommandOutcome<ParticipantCommandResponse> completeStage(UUID participantId, StageCompleteRequest request) {
        throw new UnsupportedOperationException("ParticipantService.completeStage is not implemented yet (feature/07-participants)");
    }
}
