package ua.nure.neurorobot.participants.service;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.participants.dto.ParticipantDto;
import ua.nure.neurorobot.participants.dto.StageProgressDto;

/**
 * Skeleton stand-in for {@link ParticipantDirectory} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/07-participants} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubParticipantDirectory implements ParticipantDirectory {

    @Override
    public ParticipantDto get(UUID participantId) {
        throw new UnsupportedOperationException("ParticipantDirectory.get is not implemented yet (feature/07-participants)");
    }

    @Override
    public List<ParticipantDto> listBySession(UUID sessionId) {
        return List.of();
    }

    @Override
    public List<UUID> idsBySession(UUID sessionId) {
        return List.of();
    }

    @Override
    public List<StageProgressDto> stages(UUID participantId) {
        return List.of();
    }

    @Override
    public PlayerContext context(UUID participantId) {
        throw new UnsupportedOperationException("ParticipantDirectory.context is not implemented yet (feature/07-participants)");
    }

    @Override
    public UUID sessionIdOf(UUID participantId) {
        throw new UnsupportedOperationException("ParticipantDirectory.sessionIdOf is not implemented yet (feature/07-participants)");
    }

    @Override
    public void requireInSession(UUID participantId, UUID sessionId) {
        throw new UnsupportedOperationException("ParticipantDirectory.requireInSession is not implemented yet (feature/07-participants)");
    }
}
