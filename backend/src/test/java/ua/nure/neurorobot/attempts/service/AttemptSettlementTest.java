package ua.nure.neurorobot.attempts.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.ai.DenseNetwork;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.attempts.dto.AttemptEndReason;
import ua.nure.neurorobot.attempts.dto.AttemptFinishedData;
import ua.nure.neurorobot.attempts.dto.AttemptStatus;
import ua.nure.neurorobot.attempts.model.Attempt;
import ua.nure.neurorobot.attempts.model.AttemptStep;
import ua.nure.neurorobot.attempts.repository.AttemptRepository;
import ua.nure.neurorobot.events.api.AttemptFinished;
import ua.nure.neurorobot.participants.dto.StageProgressDto;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.participants.service.ParticipantStateService;
import ua.nure.neurorobot.participants.service.PlayerContext;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;
import ua.nure.neurorobot.scores.dto.PlayerScoresDto;
import ua.nure.neurorobot.scores.service.BestScoreUpdate;
import ua.nure.neurorobot.scores.service.SettledAttempt;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.dto.StageStatus;
import ua.nure.neurorobot.sessions.service.ParticipantActivity;
import ua.nure.neurorobot.sessions.service.SessionState;
import ua.nure.neurorobot.simulation.GreedySimulationRunner;
import ua.nure.neurorobot.simulation.ReferenceModels;
import ua.nure.neurorobot.simulation.SimulationState;
import ua.nure.neurorobot.simulation.SimulationStep;
import ua.nure.neurorobot.wallet.service.AttemptRewardInput;
import ua.nure.neurorobot.wallet.service.AttemptRewards;
import ua.nure.neurorobot.wallet.service.WalletService;
import ua.nure.neurorobot.worlds.robotics.RoboticsWorld;
import ua.nure.neurorobot.worlds.service.WorldConfigService;

/** Rows T19-T23: the settlement of a finished run and the abort of a running one, with real world, runner and scoring. */
class AttemptSettlementTest {

    private final ParticipantStateService stateService = mock(ParticipantStateService.class);
    private final ParticipantDirectory directory = mock(ParticipantDirectory.class);
    private final AttemptRepository attempts = mock(AttemptRepository.class);
    private final EntityManager entityManager = mock(EntityManager.class);
    private final WorldConfigService worldConfig = mock(WorldConfigService.class);
    private final ScoreHandOver handOver = mock(ScoreHandOver.class);
    private final AttemptRewards rewards = mock(AttemptRewards.class);
    private final WalletService wallet = mock(WalletService.class);
    private final AttemptReader reader = mock(AttemptReader.class);
    private final RealtimePublisher realtime = mock(RealtimePublisher.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final RoboticsWorld world = new RoboticsWorld();
    private final GreedySimulationRunner runner = new GreedySimulationRunner(new DenseNetwork());

    private final UUID participantId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private final UUID attemptId = UUID.randomUUID();
    private final List<AttemptStatus> earlier = new ArrayList<>();
    private final List<AttemptStatus> statusSeenByCollaborators = new ArrayList<>();

    private AttemptSettlement settlement;
    private List<StageProgressDto> stages;
    private BestScoreUpdate best = new BestScoreUpdate(true, true, false);

    @BeforeEach
    void wire() {
        settlement = new AttemptSettlement(stateService, directory, attempts, entityManager, runner, worldConfig, handOver,
                rewards, wallet, reader, new AttemptAnnouncer(realtime), events, JsonMapper.builder().build(),
                Clock.fixed(AttemptTestData.NOW, ZoneOffset.UTC));
        PlayerContext context = new PlayerContext(participantId, sessionId, new SessionState(SessionStatus.ACTIVE, 1, false, 5),
                new ParticipantActivity(1, StageStatus.OPEN, 1, 3, true, false, true, true), AttemptTestData.WORLD_KEY,
                AttemptTestData.WORLD_VERSION, UUID.randomUUID(), 100, 7L, 9L);
        when(stateService.mutate(any(), any())).thenAnswer(invocation -> {
            Function<PlayerContext, Object> change = invocation.getArgument(1);
            return change.apply(context);
        });
        when(worldConfig.getStageDefinition(any(), any(), anyInt())).thenAnswer(invocation -> AttemptTestData.level(invocation.getArgument(2)));
        when(attempts.existsByParticipantIdAndStageNoAndStatusIn(any(), anyInt(), any())).thenAnswer(invocation -> {
            Collection<AttemptStatus> asked = invocation.getArgument(2);
            return earlier.stream().anyMatch(asked::contains);
        });
        when(handOver.updateBest(any(), anyBoolean())).thenAnswer(invocation -> best);
        when(rewards.grantForAttempt(any(), any())).thenReturn(60);
        when(wallet.balance(participantId)).thenReturn(160);
        stages = List.of(new StageProgressDto(1, StageStatus.OPEN, 1, 3, AttemptTestData.NOW, null),
                new StageProgressDto(2, StageStatus.LOCKED, 0, 3, null, null));
        when(directory.stages(participantId)).thenAnswer(invocation -> stages);
        when(handOver.playerScores(participantId)).thenReturn(new PlayerScoresDto(List.of(), new BigDecimal("50.000"), null));
        when(reader.toDto(any(Attempt.class), anyBoolean())).thenAnswer(invocation -> {
            Attempt a = invocation.getArgument(0);
            return AttemptTestData.dto(a.getId(), a.getStageNo(), a.getAttemptNo(), a.getStatus(), invocation.getArgument(1));
        });
    }

    private TickTarget target() {
        return new TickTarget(attemptId, participantId, sessionId, UUID.randomUUID(), 400);
    }

    private Attempt running(int stage, int attemptNo) {
        return AttemptTestData.attempt(attemptId, participantId, stage, attemptNo);
    }

    /** The final step of a real run of the model at the stage. */
    private SimulationStep finalStep(ModelSnapshot model, int stage) {
        SimulationState state = runner.start(world, stage == 1 ? 1001L : 2002L, stage);
        SimulationStep step = null;
        while (!state.environment().ended()) {
            step = runner.advance(world, model, state);
            state = step.after();
        }
        return step;
    }

    private static SimulationStep withEndReason(SimulationStep s, String endReason) {
        return new SimulationStep(s.stepNo(), s.observation(), s.action(), s.qValues(), s.reward(), s.outcomes(),
                s.mistakeDelta(), s.after(), s.done(), s.success(), endReason);
    }

    private List<RealtimeMessage> messages() {
        ArgumentCaptor<RealtimeMessage> captor = ArgumentCaptor.forClass(RealtimeMessage.class);
        verify(realtime, org.mockito.Mockito.atLeast(0)).publishAfterCommit(captor.capture());
        return captor.getAllValues();
    }

    @Test
    @DisplayName("T19 a SUCCESS is settled in order: score, best, grant, one flush, active cleared, event, step then finished message")
    void settle_whenTheRunSucceeds_followsTheSettlementOrder() {
        // red when the status is set before grantForAttempt (the collaborator sees SUCCESS instead of RUNNING)
        Attempt attempt = running(1, 1);
        when(rewards.grantForAttempt(any(), any())).thenAnswer(invocation -> {
            statusSeenByCollaborators.add(attempt.getStatus());
            return 60;
        });
        when(handOver.updateBest(any(), anyBoolean())).thenAnswer(invocation -> {
            statusSeenByCollaborators.add(attempt.getStatus());
            return best;
        });
        SimulationStep last = finalStep(ReferenceModels.ref().snapshot(), 1);

        settlement.settle(target(), attempt, last, world);

        assertThat(statusSeenByCollaborators).containsExactly(AttemptStatus.RUNNING, AttemptStatus.RUNNING);
        InOrder order = inOrder(handOver, rewards, entityManager, attempts, stateService, events, realtime);
        order.verify(handOver).updateBest(any(SettledAttempt.class), eq(true));
        order.verify(rewards).grantForAttempt(eq(participantId), any(AttemptRewardInput.class));
        order.verify(entityManager).persist(any(AttemptStep.class));
        order.verify(attempts).saveAndFlush(attempt);
        order.verify(stateService).setActiveAttempt(participantId, null);
        order.verify(events).publishEvent(any(AttemptFinished.class));
        order.verify(realtime, times(2)).publishAfterCommit(any(RealtimeMessage.class));
        verify(attempts, times(1)).saveAndFlush(any(Attempt.class));

        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.SUCCESS);
        assertThat(attempt.getEndReason()).isEqualTo(AttemptEndReason.GOAL);
        assertThat(attempt.getFinishedAt()).isEqualTo(AttemptTestData.NOW);
        assertThat(attempt.getSteps()).isEqualTo(9);
        assertThat(attempt.getSimulatedTicks()).isEqualTo(9);
        assertThat(attempt.getQualityScore()).isEqualByComparingTo("100.000");
        assertThat(attempt.getSpeedScore()).isEqualByComparingTo("100.000");
        assertThat(attempt.getCombinedScore()).isEqualByComparingTo("100.000");
        assertThat(attempt.getCoinsEarned()).isEqualTo(60);
        assertThat(attempt.getCurrentState().ended()).isTrue();

        ArgumentCaptor<SettledAttempt> settled = ArgumentCaptor.forClass(SettledAttempt.class);
        verify(handOver).updateBest(settled.capture(), eq(true));
        assertThat(settled.getValue().success()).isTrue();
        assertThat(settled.getValue().simulatedTicks()).isEqualTo(9);
        assertThat(settled.getValue().combined()).isEqualByComparingTo("100.000");
        assertThat(settled.getValue().sessionId()).isEqualTo(sessionId);
        assertThat(settled.getValue().attemptNo()).isEqualTo(1);

        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(event.capture());
        AttemptFinished finished = (AttemptFinished) event.getValue();
        assertThat(finished.status()).isEqualTo("SUCCESS");
        assertThat(finished.newBest()).isTrue();
        assertThat(finished.combinedScore()).isEqualByComparingTo("100.000");

        List<RealtimeMessage> sent = messages();
        assertThat(sent).extracting(RealtimeMessage::type).containsExactly("attempt.step", "attempt.finished");
        AttemptFinishedData data = (AttemptFinishedData) sent.get(1).data();
        assertThat(data.stateVersion()).isEqualTo(9L);
        assertThat(data.coinsEarned()).isEqualTo(60);
        assertThat(data.walletBalance()).isEqualTo(160);
        assertThat(data.newBest()).isTrue();
        assertThat(data.attempt().status()).isEqualTo(AttemptStatus.SUCCESS);
        assertThat(data.stages()).isEqualTo(stages);
        assertThat(data.scores().overallScore()).isEqualByComparingTo("50.000");
        assertThat(data.participantId()).isEqualTo(participantId);
    }

    @Test
    @DisplayName("T20 a FAILURE (LOOP and TICK_LIMIT) scores 0.000 with no quality or speed and hands over success = false")
    void settle_whenTheRunFails_scoresZeroWithoutQualityAndSpeed() {
        // red when the combined score of a failure stays null (ck_attempt_scores would reject the row)
        SimulationStep loop = finalStep(ReferenceModels.fwd().snapshot(), 1);
        for (String reason : List.of("LOOP", "TICK_LIMIT")) {
            Attempt attempt = running(1, 1);
            best = new BestScoreUpdate(false, false, false);

            settlement.settle(target(), attempt, withEndReason(loop, reason), world);

            assertThat(attempt.getStatus()).as(reason).isEqualTo(AttemptStatus.FAILURE);
            assertThat(attempt.getEndReason()).isEqualTo(AttemptEndReason.valueOf(reason));
            assertThat(attempt.getCombinedScore()).isEqualByComparingTo("0.000");
            assertThat(attempt.getQualityScore()).isNull();
            assertThat(attempt.getSpeedScore()).isNull();
            assertThat(attempt.getSimulatedTicks()).isEqualTo(6);
            assertThat(attempt.getCoinsEarned()).isEqualTo(60);
        }
        ArgumentCaptor<SettledAttempt> settled = ArgumentCaptor.forClass(SettledAttempt.class);
        verify(handOver, times(2)).updateBest(settled.capture(), eq(false));
        assertThat(settled.getAllValues()).allSatisfy(s -> {
            assertThat(s.success()).isFalse();
            assertThat(s.quality()).isNull();
            assertThat(s.speed()).isNull();
            assertThat(s.combined()).isEqualByComparingTo("0.000");
            assertThat(s.simulatedTicks()).isEqualTo(6);
        });
        ArgumentCaptor<AttemptRewardInput> input = ArgumentCaptor.forClass(AttemptRewardInput.class);
        verify(rewards, times(2)).grantForAttempt(eq(participantId), input.capture());
        assertThat(input.getAllValues()).allSatisfy(i -> {
            assertThat(i.success()).isFalse();
            assertThat(i.firstSuccessOfStage()).isFalse();
        });
    }

    private AttemptRewardInput settleWithEarlier(List<AttemptStatus> before, SimulationStep last) {
        earlier.clear();
        earlier.addAll(before);
        org.mockito.Mockito.clearInvocations(rewards, handOver);
        settlement.settle(target(), running(1, before.size() + 1), last, world);
        ArgumentCaptor<AttemptRewardInput> input = ArgumentCaptor.forClass(AttemptRewardInput.class);
        verify(rewards).grantForAttempt(eq(participantId), input.capture());
        return input.getValue();
    }

    @Test
    @DisplayName("T21 first-settled and first-success come from earlier SUCCESS and FAILURE rows only; RUNNING and ABORTED never count")
    void settle_derivesTheFirstFlagsFromEarlierSettledAttempts() {
        // red when an ABORTED attempt counts as settled (firstSettled turns false)
        SimulationStep win = finalStep(ReferenceModels.ref().snapshot(), 1);
        SimulationStep loss = finalStep(ReferenceModels.fwd().snapshot(), 1);

        AttemptRewardInput none = settleWithEarlier(List.of(), win);
        assertThat(none.firstSettledOfStage()).isTrue();
        assertThat(none.firstSuccessOfStage()).isTrue();

        AttemptRewardInput afterFailure = settleWithEarlier(List.of(AttemptStatus.FAILURE), win);
        assertThat(afterFailure.firstSettledOfStage()).isFalse();
        assertThat(afterFailure.firstSuccessOfStage()).isTrue();

        AttemptRewardInput afterSuccess = settleWithEarlier(List.of(AttemptStatus.SUCCESS), win);
        assertThat(afterSuccess.firstSettledOfStage()).isFalse();
        assertThat(afterSuccess.firstSuccessOfStage()).isFalse();

        AttemptRewardInput afterAborted = settleWithEarlier(List.of(AttemptStatus.ABORTED, AttemptStatus.RUNNING), win);
        assertThat(afterAborted.firstSettledOfStage()).isTrue();
        assertThat(afterAborted.firstSuccessOfStage()).isTrue();

        AttemptRewardInput failureAfterNothing = settleWithEarlier(List.of(), loss);
        assertThat(failureAfterNothing.firstSettledOfStage()).isTrue();
        assertThat(failureAfterNothing.firstSuccessOfStage()).isFalse();
        verify(handOver).updateBest(any(SettledAttempt.class), eq(false));
    }

    @Test
    @DisplayName("T22 the last allowed attempt of an OPEN stage marks it WAITING once; other numbers or stage states never do; no participant.status is sent")
    void settle_marksTheStageWaitingOnlyAfterTheLastAllowedAttempt() {
        // red when '>' replaces '>=' (the third attempt would not mark the stage)
        SimulationStep win = finalStep(ReferenceModels.ref().snapshot(), 1);

        settlement.settle(target(), running(1, 3), win, world);
        verify(stateService, times(1)).markStageWaiting(participantId, 1);
        assertThat(messages()).extracting(RealtimeMessage::type).containsOnly("attempt.step", "attempt.finished");

        org.mockito.Mockito.clearInvocations(stateService);
        settlement.settle(target(), running(1, 2), win, world);
        verify(stateService, never()).markStageWaiting(any(), anyInt());

        stages = List.of(new StageProgressDto(1, StageStatus.CLOSED, 3, 3, AttemptTestData.NOW, AttemptTestData.NOW),
                new StageProgressDto(2, StageStatus.OPEN, 0, 3, AttemptTestData.NOW, null));
        settlement.settle(target(), running(1, 3), win, world);
        verify(stateService, never()).markStageWaiting(any(), anyInt());

        stages = List.of(new StageProgressDto(2, StageStatus.OPEN, 0, 3, AttemptTestData.NOW, null));
        settlement.settle(target(), running(1, 3), win, world);
        verify(stateService, never()).markStageWaiting(any(), anyInt());
    }

    @Test
    @DisplayName("T23 an abort ends a RUNNING attempt without score, best or grant; a settled or missing attempt is left alone")
    void abort_endsTheRunningAttemptWithoutScoring() {
        // red when the abort grants coins (rewards would be called)
        Attempt attempt = running(2, 1);
        attempt.setSteps(2);
        when(attempts.findById(attemptId)).thenReturn(Optional.of(attempt));

        settlement.abort(participantId, attemptId, sessionId, AttemptEndReason.STAGE_CLOSED);

        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.ABORTED);
        assertThat(attempt.getEndReason()).isEqualTo(AttemptEndReason.STAGE_CLOSED);
        assertThat(attempt.getFinishedAt()).isEqualTo(AttemptTestData.NOW);
        assertThat(attempt.getCombinedScore()).isNull();
        assertThat(attempt.getCoinsEarned()).isZero();
        verify(attempts).saveAndFlush(attempt);
        verify(stateService).setActiveAttempt(participantId, null);
        verifyNoInteractions(rewards);
        verify(handOver, never()).updateBest(any(), anyBoolean());

        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(event.capture());
        AttemptFinished finished = (AttemptFinished) event.getValue();
        assertThat(finished.status()).isEqualTo("ABORTED");
        assertThat(finished.combinedScore()).isNull();
        assertThat(finished.newBest()).isFalse();
        assertThat(finished.stageNo()).isEqualTo(2);
        assertThat(finished.sessionId()).isEqualTo(sessionId);

        List<RealtimeMessage> sent = messages();
        assertThat(sent).hasSize(1);
        assertThat(sent.get(0).type()).isEqualTo("attempt.finished");
        AttemptFinishedData data = (AttemptFinishedData) sent.get(0).data();
        assertThat(data.coinsEarned()).isZero();
        assertThat(data.newBest()).isFalse();
        assertThat(data.stateVersion()).isEqualTo(9L);
        assertThat(data.walletBalance()).isEqualTo(160);
        assertThat(data.attempt().status()).isEqualTo(AttemptStatus.ABORTED);

        // a settled row and a missing row: nothing happens
        org.mockito.Mockito.clearInvocations(attempts, stateService, events, realtime);
        attempt.setStatus(AttemptStatus.SUCCESS);
        settlement.abort(participantId, attemptId, sessionId, AttemptEndReason.SESSION_FINISHED);
        when(attempts.findById(attemptId)).thenReturn(Optional.empty());
        settlement.abort(participantId, attemptId, sessionId, AttemptEndReason.SESSION_FINISHED);
        verify(attempts, never()).saveAndFlush(any());
        verify(stateService, never()).setActiveAttempt(any(), any());
        verifyNoInteractions(events, realtime);
        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.SUCCESS);
    }
}
