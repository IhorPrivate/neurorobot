package ua.nure.neurorobot.participants.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.participants.dto.ParticipantDto;
import ua.nure.neurorobot.participants.dto.StageProgressDto;
import ua.nure.neurorobot.participants.model.Participant;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.dto.StageStatus;
import ua.nure.neurorobot.sessions.service.ParticipantActivity;
import ua.nure.neurorobot.sessions.service.SessionState;

/** Rows U11 to U14: read access to participants over a real {@link StateHead} on mocked repositories. */
class DefaultParticipantDirectoryTest {

    private final HeadFixture fx = new HeadFixture();
    private final DefaultParticipantDirectory directory =
            new DefaultParticipantDirectory(fx.participants, fx.head, fx.clock, HeadFixture.properties());

    @BeforeEach
    void begin() {
        fx.begin();
    }

    @AfterEach
    void end() {
        fx.end();
    }

    private Participant other(String alias) {
        Participant participant = new Participant();
        ReflectionTestUtils.setField(participant, "id", UUID.randomUUID());
        participant.setSessionId(fx.sessionId);
        participant.setAlias(alias);
        participant.setRobotName("Bolt");
        participant.setAvatar(fx.participant.getAvatar());
        participant.setJoinedAt(HeadFixture.NOW.minusSeconds(100));
        return participant;
    }

    @Test
    @DisplayName("U11 context: activity from the current stage row and the level; stage 0 LOCKED, over by status CLOSED without a world call; next equals version")
    void u11_context_buildsTheActivity() {
        // red when hasModel is always true (the participant without a model reads as having one)
        fx.state.setCurrentStage(1);
        fx.state.setActiveAttemptId(UUID.randomUUID());
        fx.session = new SessionState(SessionStatus.ACTIVE, 1, false, 9L);
        fx.stageRow(1, StageStatus.OPEN, 2);
        fx.level = HeadFixture.level(3, List.of("w1"));

        PlayerContext context = directory.context(fx.participantId);

        ParticipantActivity activity = context.activity();
        assertThat(activity.stage()).isEqualTo(1);
        assertThat(activity.stageStatus()).isEqualTo(StageStatus.OPEN);
        assertThat(activity.attemptsUsed()).isEqualTo(2);
        assertThat(activity.maxAttempts()).isEqualTo(3);
        assertThat(activity.attemptRunning()).isTrue();
        assertThat(activity.trainingActive()).isFalse();
        assertThat(activity.hasModel()).isFalse();
        assertThat(activity.weightsEditableAtStage()).isTrue();
        assertThat(context.stateVersion()).isEqualTo(5L);
        assertThat(context.nextStateVersion()).isEqualTo(5L);
        assertThat(context.walletBalance()).isEqualTo(50);
        assertThat(context.worldKey()).isEqualTo(HeadFixture.WORLD_KEY);
        assertThat(context.session().version()).isEqualTo(9L);

        UUID model = UUID.randomUUID();
        fx.state.setCurrentModelId(model);
        fx.state.setActiveAttemptId(null);
        fx.state.setActiveTrainingJobId(UUID.randomUUID());
        fx.level = HeadFixture.level(3, List.of());
        PlayerContext second = directory.context(fx.participantId);
        assertThat(second.activity().hasModel()).isTrue();
        assertThat(second.activity().attemptRunning()).isFalse();
        assertThat(second.activity().trainingActive()).isTrue();
        assertThat(second.activity().weightsEditableAtStage()).isFalse();
        assertThat(second.currentModelId()).isEqualTo(model);

        clearInvocations(fx.worlds);
        fx.state.setCurrentStage(0);
        assertThat(directory.context(fx.participantId).activity().stageStatus()).isEqualTo(StageStatus.LOCKED);
        fx.state.setCurrentStage(3);
        fx.session = new SessionState(SessionStatus.FINISHED, 3, false, 9L);
        assertThat(directory.context(fx.participantId).activity().stageStatus()).isEqualTo(StageStatus.CLOSED);
        verify(fx.worlds, never()).getStageDefinition(anyString(), anyString(), anyInt());

        fx.state.setCurrentStage(1);
        StateHead.Locked locked = fx.head.lock(fx.participantId);
        PlayerContext bumped = fx.head.bumpOnce(locked);
        assertThat(bumped.stateVersion()).isEqualTo(5L);
        assertThat(bumped.nextStateVersion()).isEqualTo(6L);
        PlayerContext after = directory.context(fx.participantId);
        assertThat(after.stateVersion()).isEqualTo(5L);
        assertThat(after.nextStateVersion()).isEqualTo(5L);
    }

    // red when: activity() treats every stage above 2 as closed (no status test)
    @Test
    @DisplayName("U11b A13 ACTIVE at stage 4: the activity comes from row 4 and level 4")
    void u11b_a13_context_atStageFour() {
        fx.session = new SessionState(SessionStatus.ACTIVE, 4, false, 9L);
        fx.state.setCurrentStage(4);
        fx.stageRow(4, StageStatus.OPEN, 2);
        fx.level = HeadFixture.level(3, List.of("w1"));

        ParticipantActivity activity = directory.context(fx.participantId).activity();

        assertThat(activity.stage()).isEqualTo(4);
        assertThat(activity.stageStatus()).isEqualTo(StageStatus.OPEN);
        assertThat(activity.attemptsUsed()).isEqualTo(2);
        assertThat(activity.maxAttempts()).isEqualTo(3);
        assertThat(activity.weightsEditableAtStage()).isTrue();
        verify(fx.worlds).getStageDefinition(HeadFixture.WORLD_KEY, HeadFixture.WORLD_VERSION, 4);
    }

    // red when: activity() decides "over" by the stage number above 2 instead of the session status
    @Test
    @DisplayName("U11c A14 a FINISHED or CANCELLED session gives a CLOSED activity whatever the stage; LOBBY stage 0 is LOCKED")
    void u11c_a14_context_overByStatus() {
        fx.stageRow(1, StageStatus.OPEN, 2);
        fx.stageRow(2, StageStatus.OPEN, 2);
        SessionState[] over = {new SessionState(SessionStatus.FINISHED, 2, false, 9L),
            new SessionState(SessionStatus.FINISHED, 3, false, 9L),
            new SessionState(SessionStatus.FINISHED, 6, false, 9L),
            new SessionState(SessionStatus.CANCELLED, 0, false, 9L)};
        int[] participantStages = {2, 3, 6, 1};
        clearInvocations(fx.worlds, fx.stageRows);

        for (int i = 0; i < over.length; i++) {
            fx.session = over[i];
            fx.state.setCurrentStage(participantStages[i]);
            ParticipantActivity activity = directory.context(fx.participantId).activity();

            String label = over[i].status() + " at stage " + participantStages[i];
            assertThat(activity.stage()).as(label).isEqualTo(participantStages[i]);
            assertThat(activity.stageStatus()).as(label).isEqualTo(StageStatus.CLOSED);
            assertThat(activity.attemptsUsed()).as(label).isZero();
            assertThat(activity.maxAttempts()).as(label).isZero();
            assertThat(activity.weightsEditableAtStage()).as(label).isFalse();
        }
        fx.session = new SessionState(SessionStatus.LOBBY, 0, false, 9L);
        fx.state.setCurrentStage(0);
        assertThat(directory.context(fx.participantId).activity().stageStatus()).isEqualTo(StageStatus.LOCKED);

        verify(fx.worlds, never()).getStageDefinition(anyString(), anyString(), anyInt());
        verify(fx.stageRows, never()).findById(any());
    }

    @Test
    @DisplayName("U12 get of an unknown participant and requireInSession of another session answer PARTICIPANT_NOT_FOUND")
    void u12_get_andRequireInSession_ownership() {
        // red when requireInSession skips the session comparison
        UUID unknown = UUID.randomUUID();
        when(fx.participants.findById(unknown)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> directory.get(unknown))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.PARTICIPANT_NOT_FOUND));
        assertThatThrownBy(() -> directory.requireInSession(fx.participantId, UUID.randomUUID()))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.PARTICIPANT_NOT_FOUND));
        assertThatCode(() -> directory.requireInSession(fx.participantId, fx.sessionId)).doesNotThrowAnyException();
        assertThat(directory.sessionIdOf(fx.participantId)).isEqualTo(fx.sessionId);
        assertThat(directory.get(fx.participantId).alias()).isEqualTo("Robo");
    }

    @Test
    @DisplayName("U13 online: connected is online; a sign of life 45 s ago is online, 45 s and 1 ms ago is not; never seen is not")
    void u13_online_followsThePresenceTimeout() {
        // red when the presence timeout is ignored (a participant seen long ago stays online)
        Instant now = HeadFixture.NOW;
        fx.participant.setConnected(true);
        fx.participant.setLastSeenAt(null);
        assertThat(directory.get(fx.participantId).online()).isTrue();

        fx.participant.setConnected(false);
        fx.participant.setLastSeenAt(now.minusSeconds(45));
        assertThat(directory.get(fx.participantId).online()).isTrue();

        fx.participant.setLastSeenAt(now.minusSeconds(45).minusMillis(1));
        assertThat(directory.get(fx.participantId).online()).isFalse();

        fx.participant.setLastSeenAt(null);
        ParticipantDto never = directory.get(fx.participantId);
        assertThat(never.online()).isFalse();
        assertThat(never.lastSeenAt()).isNull();
    }

    @Test
    @DisplayName("U14 listBySession and idsBySession keep the join order of the repository; stages carries maxAttempts of each level")
    void u14_lists_inJoinOrder_andStages() {
        // red when the listing orders by something else than the join order (the ordered repository method is not used)
        Participant first = other("Zed");
        Participant second = other("Amy");
        when(fx.participants.findBySessionIdOrderByJoinedAtAscIdAsc(fx.sessionId)).thenReturn(List.of(first, second));

        assertThat(directory.listBySession(fx.sessionId)).extracting(ParticipantDto::alias).containsExactly("Zed", "Amy");
        assertThat(directory.idsBySession(fx.sessionId)).containsExactly(first.getId(), second.getId());

        fx.stageRow(1, StageStatus.CLOSED, 3);
        fx.stageRow(2, StageStatus.OPEN, 1);
        when(fx.worlds.getStageDefinition(HeadFixture.WORLD_KEY, HeadFixture.WORLD_VERSION, 1))
                .thenReturn(HeadFixture.level(3, List.of("w1")));
        when(fx.worlds.getStageDefinition(HeadFixture.WORLD_KEY, HeadFixture.WORLD_VERSION, 2))
                .thenReturn(HeadFixture.level(2, List.of()));

        List<StageProgressDto> stages = directory.stages(fx.participantId);

        assertThat(stages).extracting(StageProgressDto::stageNo).containsExactly(1, 2);
        assertThat(stages).extracting(StageProgressDto::maxAttempts).containsExactly(3, 2);
        assertThat(stages).extracting(StageProgressDto::attemptsUsed).containsExactly(3, 1);
        assertThat(stages).extracting(StageProgressDto::status).containsExactly(StageStatus.CLOSED, StageStatus.OPEN);
    }
}
