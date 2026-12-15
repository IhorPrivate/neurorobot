package ua.nure.neurorobot.participants.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import ua.nure.neurorobot.infra.config.NeurorobotProperties;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.participants.dto.ParticipantDto;
import ua.nure.neurorobot.participants.dto.ParticipantStatusData;
import ua.nure.neurorobot.participants.dto.StageProgressDto;
import ua.nure.neurorobot.participants.model.Participant;
import ua.nure.neurorobot.participants.model.ParticipantState;
import ua.nure.neurorobot.participants.repository.ParticipantRepository;
import ua.nure.neurorobot.participants.repository.ParticipantStateRepository;
import ua.nure.neurorobot.realtime.service.Audience;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;

/** Sends {@code participant.status} to the teacher's destination after the current transaction commits. */
@Component
public class ParticipantStatusPublisher {

    private static final String EVENT_TYPE = "participant.status";

    /** The reason of a status event; the name is the {@code change} field of {@code events.md}. */
    public enum StatusChange {
        /** The participant joined. */
        JOINED,
        /** The participant returned with the recovery code (or a join was replayed). */
        RECOVERED,
        /** Ready in the lobby. */
        READY,
        /** Not ready in the lobby. */
        NOT_READY,
        /** The stage was completed and the participant waits for the teacher. */
        WAITING,
        /** A sign of life after being offline. */
        ONLINE,
        /** The presence timeout passed. */
        OFFLINE
    }

    private final RealtimePublisher realtime;
    private final ParticipantRepository participants;
    private final ParticipantStateRepository states;
    private final StateHead head;
    private final Clock clock;
    private final Duration presenceTimeout;

    /**
     * @param realtime     the socket publisher
     * @param participants participant rows
     * @param states       state rows
     * @param head         stage rows
     * @param clock        application clock
     * @param properties   platform limits
     */
    ParticipantStatusPublisher(RealtimePublisher realtime, ParticipantRepository participants,
                               ParticipantStateRepository states, StateHead head, Clock clock,
                               NeurorobotProperties properties) {
        this.realtime = realtime;
        this.participants = participants;
        this.states = states;
        this.head = head;
        this.clock = clock;
        this.presenceTimeout = properties.limits().presenceTimeout();
    }

    /**
     * Publishes the participant as the entity holds it now.
     *
     * @param participantId the participant
     * @param change        what happened
     */
    public void publish(UUID participantId, StatusChange change) {
        Participant participant = load(participantId);
        send(participant, change, ParticipantMapper.toDto(participant, clock.instant(), presenceTimeout));
    }

    /**
     * Publishes the participant with presence values that are fresher than the loaded entity (after a targeted update).
     *
     * @param participantId the participant
     * @param change        what happened
     * @param connected     a socket is open
     * @param lastSeenAt    last sign of life
     */
    public void publishPresence(UUID participantId, StatusChange change, boolean connected, Instant lastSeenAt) {
        Participant participant = load(participantId);
        send(participant, change,
                ParticipantMapper.toDto(participant, connected, lastSeenAt, clock.instant(), presenceTimeout));
    }

    private void send(Participant participant, StatusChange change, ParticipantDto dto) {
        ParticipantState state = states.findById(participant.getId()).orElseThrow(
                () -> new ApiException(ProblemCode.PARTICIPANT_NOT_FOUND, "The participant does not exist."));
        List<StageProgressDto> stages = head.stages(participant.getId(), participant.getSessionId());
        realtime.publishAfterCommit(new RealtimeMessage(participant.getSessionId(), Set.of(Audience.ADMIN), null,
                EVENT_TYPE, new ParticipantStatusData(dto, state.getCurrentStage(), stages, change.name())));
    }

    private Participant load(UUID participantId) {
        return participants.findById(participantId).orElseThrow(
                () -> new ApiException(ProblemCode.PARTICIPANT_NOT_FOUND, "The participant does not exist."));
    }
}
