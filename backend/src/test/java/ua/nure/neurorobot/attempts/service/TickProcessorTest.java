package ua.nure.neurorobot.attempts.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import jakarta.persistence.EntityManager;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.attempts.dto.AttemptStatus;
import ua.nure.neurorobot.attempts.dto.AttemptStepData;
import ua.nure.neurorobot.attempts.model.Attempt;
import ua.nure.neurorobot.attempts.model.AttemptStep;
import ua.nure.neurorobot.attempts.repository.AttemptRepository;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.realtime.service.Audience;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.service.DefaultSessionClock;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionState;
import ua.nure.neurorobot.simulation.ReferenceModels;
import ua.nure.neurorobot.simulation.SimulationRunner;
import ua.nure.neurorobot.simulation.SimulationState;
import ua.nure.neurorobot.simulation.SimulationStep;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.service.WorldRegistry;

/** Rows T16-T18: one tick in one transaction. */
class TickProcessorTest {

    private final SessionQuery sessions = mock(SessionQuery.class);
    private final AttemptRepository attempts = mock(AttemptRepository.class);
    private final EntityManager entityManager = mock(EntityManager.class);
    private final WorldRegistry registry = mock(WorldRegistry.class);
    private final WorldAdapter world = mock(WorldAdapter.class);
    private final SimulationRunner runner = mock(SimulationRunner.class);
    private final AttemptSettlement settlement = mock(AttemptSettlement.class);
    private final RealtimePublisher realtime = mock(RealtimePublisher.class);
    private final JsonMapper json = JsonMapper.builder().build();
    private final ModelSnapshot model = ReferenceModels.ref().snapshot();

    private final UUID attemptId = UUID.randomUUID();
    private final UUID participantId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private final TickTarget target = new TickTarget(attemptId, participantId, sessionId, model.id(), 400);

    private TickProcessor processor;
    private Attempt attempt;

    @BeforeEach
    void wire() {
        processor = new TickProcessor(sessions, new DefaultSessionClock(Clock.fixed(AttemptTestData.NOW, ZoneOffset.UTC)),
                attempts, entityManager, registry, runner, settlement, new AttemptAnnouncer(realtime), json);
        attempt = AttemptTestData.attempt(attemptId, participantId, 1, 2);
        attempt.setSteps(3);
        attempt.setCurrentState(AttemptTestData.state(3, false));
        when(attempts.findById(attemptId)).thenReturn(Optional.of(attempt));
        when(registry.get(AttemptTestData.WORLD_KEY, AttemptTestData.WORLD_VERSION)).thenReturn(world);
        when(sessions.lockForPlayerCommand(sessionId)).thenReturn(new SessionState(SessionStatus.ACTIVE, 1, false, 5));
    }

    @Test
    @DisplayName("T16 a non-final tick locks the session before reading the attempt, records step n+1, rounds the sum, announces to player and admin")
    void tick_whenTheRunContinues_recordsOneStepAndAnnouncesIt() {
        // red when the attempt is read before the session lock (the order check fails)
        SimulationStep step = new SimulationStep(4, new double[] {1.0, 0.0, 0.5, 0.0}, "MOVE_LEFT",
                new double[] {0.1, 0.2, 0.3}, 0.15000000000000002, List.of("PROGRESS", "STEP"), 0,
                new SimulationState(AttemptTestData.state(4, false), 4, 1, 2, 3, 1, 0.12345), false, false, null);
        when(runner.advance(any(WorldAdapter.class), any(ModelSnapshot.class), any(SimulationState.class))).thenReturn(step);

        TickOutcome outcome = processor.tick(target, model);

        assertThat(outcome).isEqualTo(TickOutcome.CONTINUE);
        InOrder order = inOrder(sessions, attempts);
        order.verify(sessions).lockForPlayerCommand(sessionId);
        order.verify(attempts).findById(attemptId);
        ArgumentCaptor<SimulationState> before = ArgumentCaptor.forClass(SimulationState.class);
        verify(runner).advance(any(WorldAdapter.class), any(ModelSnapshot.class), before.capture());
        assertThat(before.getValue().stepNo()).isEqualTo(3);

        ArgumentCaptor<Object> persisted = ArgumentCaptor.forClass(Object.class);
        verify(entityManager).persist(persisted.capture());
        AttemptStep row = (AttemptStep) persisted.getValue();
        assertThat(row.getId().getAttemptId()).isEqualTo(attemptId);
        assertThat(row.getId().getStepNo()).isEqualTo(4);
        assertThat(row.getAction()).isEqualTo("MOVE_LEFT");
        assertThat(row.getReward()).isEqualByComparingTo("0.1500");

        assertThat(attempt.getSteps()).isEqualTo(4);
        assertThat(attempt.getCollisions()).isEqualTo(1);
        assertThat(attempt.getDangerousDecisions()).isEqualTo(2);
        assertThat(attempt.getOtherMistakes()).isEqualTo(3);
        assertThat(attempt.getMistakes()).isEqualTo(6);
        assertThat(attempt.getBonusesCollected()).isEqualTo(1);
        assertThat(attempt.getRewardSum()).isEqualTo(new BigDecimal("0.1235"));
        assertThat(attempt.getCurrentState().tick()).isEqualTo(4);
        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.RUNNING);
        verify(attempts).saveAndFlush(attempt);
        verify(settlement, never()).settle(any(), any(), any(), any());

        ArgumentCaptor<RealtimeMessage> message = ArgumentCaptor.forClass(RealtimeMessage.class);
        verify(realtime).publishAfterCommit(message.capture());
        RealtimeMessage sent = message.getValue();
        assertThat(sent.type()).isEqualTo("attempt.step");
        assertThat(sent.audiences()).isEqualTo(Set.of(Audience.PLAYER, Audience.ADMIN));
        assertThat(sent.sessionId()).isEqualTo(sessionId);
        assertThat(sent.participantId()).isEqualTo(participantId);
        AttemptStepData data = (AttemptStepData) sent.data();
        assertThat(data.attemptId()).isEqualTo(attemptId);
        assertThat(data.participantId()).isEqualTo(participantId);
        assertThat(data.stageNo()).isEqualTo(1);
        assertThat(data.attemptNo()).isEqualTo(2);
        assertThat(data.step().stepNo()).isEqualTo(4);
        assertThat(data.step().observation()).containsExactly(1.0, 0.0, 0.5, 0.0);
        assertThat(data.step().qValues()).containsExactly(0.1, 0.2, 0.3);
        assertThat(data.step().events()).containsExactly("PROGRESS", "STEP");
        assertThat(data.step().reward()).isEqualTo(0.15);
    }

    @Test
    @DisplayName("T17 a paused, LOBBY or FINISHED session freezes the tick: the runner is not called and nothing is written or sent")
    void tick_whenTheSessionCannotAdvance_isFrozenAndWritesNothing() {
        // red when the canAdvance check is dropped (the runner would be called)
        for (SessionState frozen : List.of(new SessionState(SessionStatus.ACTIVE, 1, true, 6),
                new SessionState(SessionStatus.LOBBY, 0, false, 1), new SessionState(SessionStatus.FINISHED, 3, false, 9))) {
            when(sessions.lockForPlayerCommand(sessionId)).thenReturn(frozen);

            assertThat(processor.tick(target, model)).as(frozen.toString()).isEqualTo(TickOutcome.FROZEN);
        }
        verifyNoInteractions(runner, entityManager, realtime, settlement);
        verify(attempts, never()).saveAndFlush(any());
        assertThat(attempt.getSteps()).isEqualTo(3);
    }

    @Test
    @DisplayName("T18 a missing or settled attempt stops the run and writes nothing")
    void tick_whenTheAttemptOrSessionIsGone_stopsTheRun() {
        // red when an ABORTED attempt is ticked (the runner would be called)
        attempt.setStatus(AttemptStatus.ABORTED);
        assertThat(processor.tick(target, model)).isEqualTo(TickOutcome.STOPPED);

        attempt.setStatus(AttemptStatus.SUCCESS);
        assertThat(processor.tick(target, model)).isEqualTo(TickOutcome.STOPPED);

        when(attempts.findById(attemptId)).thenReturn(Optional.empty());
        assertThat(processor.tick(target, model)).isEqualTo(TickOutcome.STOPPED);

        verifyNoInteractions(runner, entityManager, realtime, settlement);
        verify(attempts, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("T61 every failure of the session lock, SESSION_NOT_FOUND included, leaves the transaction as the exception")
    void tick_whenTheLockFailsForAnotherReason_rethrows() {
        // red when the lock failure is caught inside the transaction (it would be marked rollback-only and fail at commit)
        for (ProblemCode code : new ProblemCode[] {ProblemCode.SESSION_FINISHED, ProblemCode.SESSION_NOT_FOUND}) {
            org.mockito.Mockito.doThrow(new ApiException(code, "x")).when(sessions).lockForPlayerCommand(sessionId);

            org.assertj.core.api.Assertions.assertThatThrownBy(() -> processor.tick(target, model))
                    .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(code));
        }
        verifyNoInteractions(runner, entityManager, realtime, settlement);
    }
}
