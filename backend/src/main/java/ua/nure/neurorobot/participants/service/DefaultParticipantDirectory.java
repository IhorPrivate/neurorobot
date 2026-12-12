package ua.nure.neurorobot.participants.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.nure.neurorobot.infra.config.NeurorobotProperties;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.participants.dto.ParticipantDto;
import ua.nure.neurorobot.participants.dto.StageProgressDto;
import ua.nure.neurorobot.participants.model.Participant;
import ua.nure.neurorobot.participants.repository.ParticipantRepository;

/** Read access to participants for other modules (join order: {@code joined_at}, then id). */
@Service
@Transactional(readOnly = true)
public class DefaultParticipantDirectory implements ParticipantDirectory {

    private final ParticipantRepository participants;
    private final StateHead head;
    private final Clock clock;
    private final Duration presenceTimeout;

    DefaultParticipantDirectory(ParticipantRepository participants, StateHead head, Clock clock,
                                NeurorobotProperties properties) {
        this.participants = participants;
        this.head = head;
        this.clock = clock;
        this.presenceTimeout = properties.limits().presenceTimeout();
    }

    @Override
    public ParticipantDto get(UUID participantId) {
        return ParticipantMapper.toDto(find(participantId), clock.instant(), presenceTimeout);
    }

    @Override
    public List<ParticipantDto> listBySession(UUID sessionId) {
        Instant now = clock.instant();
        return participants.findBySessionIdOrderByJoinedAtAscIdAsc(sessionId).stream()
                .map(p -> ParticipantMapper.toDto(p, now, presenceTimeout))
                .toList();
    }

    @Override
    public List<UUID> idsBySession(UUID sessionId) {
        return participants.findBySessionIdOrderByJoinedAtAscIdAsc(sessionId).stream().map(Participant::getId).toList();
    }

    @Override
    public List<StageProgressDto> stages(UUID participantId) {
        return head.stages(participantId, find(participantId).getSessionId());
    }

    @Override
    public PlayerContext context(UUID participantId) {
        return head.read(participantId);
    }

    @Override
    public UUID sessionIdOf(UUID participantId) {
        return find(participantId).getSessionId();
    }

    @Override
    public void requireInSession(UUID participantId, UUID sessionId) {
        if (!sessionId.equals(find(participantId).getSessionId())) {
            throw new ApiException(ProblemCode.PARTICIPANT_NOT_FOUND, "The participant does not exist.");
        }
    }

    private Participant find(UUID participantId) {
        return participants.findById(participantId).orElseThrow(
                () -> new ApiException(ProblemCode.PARTICIPANT_NOT_FOUND, "The participant does not exist."));
    }
}
