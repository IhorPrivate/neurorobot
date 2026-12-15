package ua.nure.neurorobot.participants.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.participants.dto.ParticipantStatus;
import ua.nure.neurorobot.participants.dto.ParticipantStatusData;
import ua.nure.neurorobot.participants.dto.StageProgressDto;
import ua.nure.neurorobot.participants.service.ParticipantStatusPublisher.StatusChange;
import ua.nure.neurorobot.realtime.service.Audience;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;
import ua.nure.neurorobot.sessions.dto.StageStatus;

/** Row U35: the {@code participant.status} message goes to the teacher only and carries no secret. */
class ParticipantStatusPublisherTest {

    private final HeadFixture fx = new HeadFixture();
    private final RealtimePublisher realtime = mock(RealtimePublisher.class);
    private final StateHead head = mock(StateHead.class);
    private final ParticipantStatusPublisher publisher = new ParticipantStatusPublisher(realtime, fx.participants, fx.states,
            head, fx.clock, HeadFixture.properties());
    private final List<StageProgressDto> stages = List.of(
            new StageProgressDto(1, StageStatus.OPEN, 1, 3, HeadFixture.NOW.minusSeconds(30), null),
            new StageProgressDto(2, StageStatus.LOCKED, 0, 3, null, null));

    @Test
    @DisplayName("U35 participant.status goes to the ADMIN audience only, with type, participant, stage, stages and the change name, and no secret")
    void u35_publish_sendsToTheTeacherOnly() {
        // red when the PLAYER or SESSION audience is added, or the fresh presence values are replaced by the loaded entity
        fx.participant.setStatus(ParticipantStatus.READY);
        fx.state.setCurrentStage(1);
        when(head.stages(fx.participantId, fx.sessionId)).thenReturn(stages);

        publisher.publish(fx.participantId, StatusChange.READY);
        Instant seen = HeadFixture.NOW.minusSeconds(1);
        fx.participant.setConnected(false);
        fx.participant.setLastSeenAt(null);
        publisher.publishPresence(fx.participantId, StatusChange.ONLINE, true, seen);

        ArgumentCaptor<RealtimeMessage> captor = ArgumentCaptor.forClass(RealtimeMessage.class);
        verify(realtime, times(2)).publishAfterCommit(captor.capture());
        RealtimeMessage message = captor.getAllValues().get(0);
        assertThat(message.audiences()).isEqualTo(Set.of(Audience.ADMIN));
        assertThat(message.sessionId()).isEqualTo(fx.sessionId);
        assertThat(message.participantId()).isNull();
        assertThat(message.type()).isEqualTo("participant.status");
        ParticipantStatusData data = (ParticipantStatusData) message.data();
        assertThat(data.change()).isEqualTo("READY");
        assertThat(data.stage()).isEqualTo(1);
        assertThat(data.stages()).isEqualTo(stages);
        assertThat(data.participant().participantId()).isEqualTo(fx.participantId);
        assertThat(data.participant().status()).isEqualTo(ParticipantStatus.READY);
        assertThat(data.participant().alias()).isEqualTo("Robo");
        String json = JsonMapper.builder().build().writeValueAsString(message.data()).toLowerCase();
        assertThat(json).doesNotContain("token", "recovery", "code", "hash");

        RealtimeMessage presence = captor.getAllValues().get(1);
        assertThat(presence.audiences()).isEqualTo(Set.of(Audience.ADMIN));
        ParticipantStatusData online = (ParticipantStatusData) presence.data();
        assertThat(online.change()).isEqualTo("ONLINE");
        assertThat(online.participant().online()).isTrue();
        assertThat(online.participant().lastSeenAt()).isEqualTo(seen);

        UUID unknown = UUID.randomUUID();
        when(fx.participants.findById(unknown)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> publisher.publish(unknown, StatusChange.JOINED))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.PARTICIPANT_NOT_FOUND));
        when(fx.states.findById(fx.participantId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> publisher.publish(fx.participantId, StatusChange.JOINED))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.PARTICIPANT_NOT_FOUND));
        verify(realtime, times(2)).publishAfterCommit(any());
    }
}
