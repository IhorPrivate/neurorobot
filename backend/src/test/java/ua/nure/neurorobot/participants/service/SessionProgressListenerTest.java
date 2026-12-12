package ua.nure.neurorobot.participants.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.test.util.ReflectionTestUtils;
import ua.nure.neurorobot.events.api.SessionCancelled;
import ua.nure.neurorobot.events.api.SessionFinished;
import ua.nure.neurorobot.events.api.SessionStarted;
import ua.nure.neurorobot.events.api.StageUnlocked;
import ua.nure.neurorobot.participants.dto.ParticipantStatus;
import ua.nure.neurorobot.participants.model.Participant;
import ua.nure.neurorobot.participants.model.ParticipantState;
import ua.nure.neurorobot.participants.model.StageProgress;
import ua.nure.neurorobot.participants.model.StageProgressId;
import ua.nure.neurorobot.participants.repository.ParticipantRepository;
import ua.nure.neurorobot.participants.repository.ParticipantStateRepository;
import ua.nure.neurorobot.participants.repository.StageProgressRepository;
import ua.nure.neurorobot.sessions.dto.StageStatus;

/** Rows U29 to U31: the stage rows and statuses follow the session commands, inside the transaction of the command. */
class SessionProgressListenerTest {

    private static final Instant NOW = HeadFixture.NOW;

    private final UUID sessionId = UUID.randomUUID();
    private final UUID adminId = UUID.randomUUID();
    private final ParticipantRepository participants = mock(ParticipantRepository.class);
    private final ParticipantStateRepository states = mock(ParticipantStateRepository.class);
    private final StageProgressRepository stageRows = mock(StageProgressRepository.class);
    private final ParticipantStateService stateService = mock(ParticipantStateService.class);
    private final StateHead head = mock(StateHead.class);
    private final SessionProgressListener listener = new SessionProgressListener(participants, states, stageRows, stateService,
            head, java.time.Clock.fixed(NOW, java.time.ZoneOffset.UTC));

    /** One participant with its state and two stage rows, all wired to the mocks. */
    private record Member(UUID id, ParticipantState state, StageProgress stage1, StageProgress stage2) {
    }

    private Member member(StageStatus first, StageStatus second, int currentStage) {
        UUID id = UUID.randomUUID();
        Participant participant = new Participant();
        ReflectionTestUtils.setField(participant, "id", id);
        participant.setStatus(ParticipantStatus.READY);
        ParticipantState state = new ParticipantState();
        state.setParticipantId(id);
        state.setCurrentStage(currentStage);
        StageProgress one = row(id, 1, first);
        StageProgress two = row(id, 2, second);
        when(states.findById(id)).thenReturn(Optional.of(state));
        when(stageRows.findById(new StageProgressId(id, 1))).thenReturn(Optional.of(one));
        when(stageRows.findById(new StageProgressId(id, 2))).thenReturn(Optional.of(two));
        return new Member(id, state, one, two);
    }

    private static StageProgress row(UUID participantId, int stageNo, StageStatus status) {
        StageProgress row = new StageProgress();
        row.setId(new StageProgressId(participantId, stageNo));
        row.setStatus(status);
        return row;
    }

    private void sessionHas(Member... members) {
        List<Participant> all = new java.util.ArrayList<>();
        for (Member member : members) {
            Participant participant = new Participant();
            ReflectionTestUtils.setField(participant, "id", member.id());
            all.add(participant);
        }
        when(participants.findBySessionIdOrderByJoinedAtAscIdAsc(sessionId)).thenReturn(all);
        org.mockito.Mockito.doAnswer(invocation -> {
            Function<PlayerContext, Object> change = invocation.getArgument(1);
            return change.apply(null);
        }).when(stateService).mutate(any(), any());
    }

    private static int orderOf(String method, Class<?> event) throws NoSuchMethodException {
        Method listenerMethod = SessionProgressListener.class.getMethod(method, event);
        assertThat(listenerMethod.isAnnotationPresent(EventListener.class)).isTrue();
        return listenerMethod.getAnnotation(Order.class).value();
    }

    @Test
    @DisplayName("U29 SessionStarted opens stage 1 for every participant through mutate: OPEN with unlocked_at, PLAYING, stage 1; order 30")
    void u29_onStarted_opensStageOne() throws NoSuchMethodException {
        // red when a READY participant is left READY (no status change to PLAYING)
        Member a = member(StageStatus.LOCKED, StageStatus.LOCKED, 0);
        Member b = member(StageStatus.LOCKED, StageStatus.LOCKED, 0);
        sessionHas(a, b);

        listener.onStarted(new SessionStarted(sessionId, adminId, 4L, NOW));

        for (Member member : List.of(a, b)) {
            verify(stateService).mutate(eq(member.id()), any());
            assertThat(member.stage1().getStatus()).isEqualTo(StageStatus.OPEN);
            assertThat(member.stage1().getUnlockedAt()).isEqualTo(NOW);
            assertThat(member.stage1().getVersion()).isEqualTo(1L);
            assertThat(member.stage2().getStatus()).isEqualTo(StageStatus.LOCKED);
            assertThat(member.state().getCurrentStage()).isEqualTo(1);
            verify(head).changeStatus(member.id(), ParticipantStatus.PLAYING);
        }
        assertThat(orderOf("onStarted", SessionStarted.class)).isEqualTo(30);
    }

    @Test
    @DisplayName("U30 StageUnlocked(1, 2) closes stage 1 (OPEN or WAITING) with closed_at and opens stage 2: PLAYING, stage 2; order 30")
    void u30_onStageUnlocked_movesToTheNextStage() throws NoSuchMethodException {
        // red when a WAITING stage 1 is left open
        Member open = member(StageStatus.OPEN, StageStatus.LOCKED, 1);
        Member waiting = member(StageStatus.WAITING, StageStatus.LOCKED, 1);
        sessionHas(open, waiting);

        listener.onStageUnlocked(new StageUnlocked(sessionId, adminId, 5L, 1, 2, NOW));

        for (Member member : List.of(open, waiting)) {
            assertThat(member.stage1().getStatus()).isEqualTo(StageStatus.CLOSED);
            assertThat(member.stage1().getClosedAt()).isEqualTo(NOW);
            assertThat(member.stage2().getStatus()).isEqualTo(StageStatus.OPEN);
            assertThat(member.stage2().getUnlockedAt()).isEqualTo(NOW);
            assertThat(member.state().getCurrentStage()).isEqualTo(2);
            verify(head).changeStatus(member.id(), ParticipantStatus.PLAYING);
        }
        assertThat(orderOf("onStageUnlocked", StageUnlocked.class)).isEqualTo(30);
    }

    @Test
    @DisplayName("U30 stage numbers outside 1..2 and missing stage rows are ignored without failing; a stage that is not LOCKED is not reopened")
    void u30_onStageUnlocked_ignoresOutOfRangeStagesAndMissingRows() {
        // red when a stage number outside 1..2 is looked up or a missing row raises an error
        Member member = member(StageStatus.OPEN, StageStatus.OPEN, 2);
        sessionHas(member);

        listener.onStageUnlocked(new StageUnlocked(sessionId, adminId, 5L, 0, 3, NOW));

        assertThat(member.stage1().getStatus()).isEqualTo(StageStatus.OPEN);
        assertThat(member.stage2().getStatus()).isEqualTo(StageStatus.OPEN);
        assertThat(member.stage2().getUnlockedAt()).isNull();
        verify(stageRows, never()).findById(any());
        verify(head, never()).changeStatus(any(), any());

        when(stageRows.findById(new StageProgressId(member.id(), 2))).thenReturn(Optional.empty());
        listener.onStageUnlocked(new StageUnlocked(sessionId, adminId, 5L, 1, 2, NOW));

        assertThat(member.stage1().getStatus()).isEqualTo(StageStatus.CLOSED);
        assertThat(member.state().getCurrentStage()).isEqualTo(2);
        verify(head).changeStatus(member.id(), ParticipantStatus.PLAYING);

        listener.onStageUnlocked(new StageUnlocked(sessionId, adminId, 5L, 3, 0, NOW));
        when(stageRows.findById(new StageProgressId(member.id(), 1))).thenReturn(Optional.empty());
        listener.onStageUnlocked(new StageUnlocked(sessionId, adminId, 5L, 1, 3, NOW));

        Member reopened = member(StageStatus.CLOSED, StageStatus.OPEN, 2);
        sessionHas(reopened);
        listener.onStageUnlocked(new StageUnlocked(sessionId, adminId, 6L, 2, 2, NOW));
        assertThat(reopened.stage2().getStatus()).isEqualTo(StageStatus.CLOSED);
    }

    @Test
    @DisplayName("U31 SessionFinished and SessionCancelled close OPEN and WAITING stages, keep LOCKED ones, finish the participant at stage 3")
    void u31_onFinishedAndCancelled_finishEveryone() throws NoSuchMethodException {
        // red when LOCKED stages are closed too
        Member playing = member(StageStatus.CLOSED, StageStatus.OPEN, 2);
        Member waiting = member(StageStatus.WAITING, StageStatus.LOCKED, 1);
        sessionHas(playing, waiting);

        listener.onFinished(new SessionFinished(sessionId, adminId, 6L, 2, NOW));

        assertThat(playing.stage1().getStatus()).isEqualTo(StageStatus.CLOSED);
        assertThat(playing.stage2().getStatus()).isEqualTo(StageStatus.CLOSED);
        assertThat(playing.stage2().getClosedAt()).isEqualTo(NOW);
        assertThat(waiting.stage1().getStatus()).isEqualTo(StageStatus.CLOSED);
        assertThat(waiting.stage2().getStatus()).isEqualTo(StageStatus.LOCKED);
        assertThat(waiting.stage2().getClosedAt()).isNull();
        for (Member member : List.of(playing, waiting)) {
            assertThat(member.state().getCurrentStage()).isEqualTo(3);
            verify(head).changeStatus(member.id(), ParticipantStatus.FINISHED);
        }

        Member second = member(StageStatus.OPEN, StageStatus.LOCKED, 1);
        sessionHas(second);
        listener.onCancelled(new SessionCancelled(sessionId, adminId, 7L, 1, NOW));

        assertThat(second.stage1().getStatus()).isEqualTo(StageStatus.CLOSED);
        assertThat(second.stage2().getStatus()).isEqualTo(StageStatus.LOCKED);
        assertThat(second.state().getCurrentStage()).isEqualTo(3);
        verify(head).changeStatus(second.id(), ParticipantStatus.FINISHED);
        verify(head, never()).changeStatus(any(), eq(ParticipantStatus.PLAYING));
        assertThat(orderOf("onFinished", SessionFinished.class)).isEqualTo(30);
        assertThat(orderOf("onCancelled", SessionCancelled.class)).isEqualTo(30);
    }
}
