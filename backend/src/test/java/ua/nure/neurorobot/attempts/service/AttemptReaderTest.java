package ua.nure.neurorobot.attempts.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.ai.DenseNetwork;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.attempts.dto.ActiveAttemptDto;
import ua.nure.neurorobot.attempts.dto.AttemptDto;
import ua.nure.neurorobot.attempts.dto.AttemptEndReason;
import ua.nure.neurorobot.attempts.dto.AttemptReplay;
import ua.nure.neurorobot.attempts.dto.AttemptStatus;
import ua.nure.neurorobot.attempts.model.Attempt;
import ua.nure.neurorobot.attempts.model.AttemptStep;
import ua.nure.neurorobot.attempts.repository.AttemptRepository;
import ua.nure.neurorobot.attempts.repository.AttemptStepRepository;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.models.dto.ModelDto;
import ua.nure.neurorobot.models.dto.ModelOrigin;
import ua.nure.neurorobot.models.service.ModelQuery;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.simulation.GreedySimulationRunner;
import ua.nure.neurorobot.simulation.ReferenceModels;
import ua.nure.neurorobot.simulation.SimulationState;
import ua.nure.neurorobot.simulation.SimulationStep;
import ua.nure.neurorobot.worlds.robotics.RoboticsWorld;
import ua.nure.neurorobot.worlds.sdk.RunMode;
import ua.nure.neurorobot.worlds.service.WorldConfigService;
import ua.nure.neurorobot.worlds.service.WorldRegistry;

/** Rows T31-T32: the read side, with the real world and runner. */
class AttemptReaderTest {

    private final AttemptRepository attempts = mock(AttemptRepository.class);
    private final AttemptStepRepository steps = mock(AttemptStepRepository.class);
    private final ModelQuery models = mock(ModelQuery.class);
    private final ScoreHandOver handOver = mock(ScoreHandOver.class);
    private final ParticipantDirectory directory = mock(ParticipantDirectory.class);
    private final WorldRegistry registry = mock(WorldRegistry.class);
    private final WorldConfigService worldConfig = mock(WorldConfigService.class);
    private final JsonMapper json = JsonMapper.builder().build();
    private final RoboticsWorld world = new RoboticsWorld();
    private final GreedySimulationRunner runner = new GreedySimulationRunner(new DenseNetwork());
    private final UUID participantId = UUID.randomUUID();
    private final UUID modelId = UUID.randomUUID();

    private AttemptReader reader;

    @BeforeEach
    void wire() {
        reader = new AttemptReader(attempts, steps, models, handOver, directory, registry, worldConfig, runner, json);
        ModelSnapshot snapshot = new ModelSnapshot(modelId, 3, null, ReferenceModels.ref().architecture(),
                ReferenceModels.ref().parameters(), "0".repeat(64));
        when(models.snapshot(participantId, modelId)).thenReturn(snapshot);
        when(registry.get(AttemptTestData.WORLD_KEY, AttemptTestData.WORLD_VERSION)).thenReturn(world);
        when(worldConfig.getStageDefinition(any(), any(), org.mockito.ArgumentMatchers.anyInt()))
                .thenAnswer(invocation -> AttemptTestData.level(invocation.getArgument(2)));
    }

    private Attempt row(int stage, int no, AttemptStatus status) {
        Attempt a = AttemptTestData.attempt(UUID.randomUUID(), participantId, stage, no);
        a.setModelId(modelId);
        a.setStatus(status);
        switch (status) {
            case RUNNING -> a.setSteps(4);
            case SUCCESS -> {
                a.setEndReason(AttemptEndReason.GOAL);
                a.setFinishedAt(Instant.parse("2026-12-14T10:01:00Z"));
                a.setSteps(9);
                a.setSimulatedTicks(9);
                a.setQualityScore(new BigDecimal("88.000"));
                a.setSpeedScore(new BigDecimal("100.000"));
                a.setCombinedScore(new BigDecimal("94.000"));
                a.setDangerousDecisions(2);
                a.setMistakes(2);
                a.setCoinsEarned(60);
                a.setRewardSum(new BigDecimal("0.7400"));
            }
            case FAILURE -> {
                a.setEndReason(AttemptEndReason.LOOP);
                a.setFinishedAt(Instant.parse("2026-12-14T10:01:00Z"));
                a.setSteps(6);
                a.setSimulatedTicks(6);
                a.setCombinedScore(new BigDecimal("0.000"));
                a.setCollisions(1);
                a.setMistakes(1);
                a.setCoinsEarned(20);
            }
            case ABORTED -> {
                a.setEndReason(AttemptEndReason.STAGE_CLOSED);
                a.setFinishedAt(Instant.parse("2026-12-14T10:01:00Z"));
                a.setSteps(2);
            }
        }
        return a;
    }

    @Test
    @DisplayName("T31 the list maps each status with its nulls, keeps stage-then-attempt order, filters by stage, flags the best and reads the revision of the model")
    void list_mapsEveryStatusAndFlagsTheBest() {
        // red when best is always false (the success of stage 1 would not be flagged)
        Attempt running = row(1, 1, AttemptStatus.RUNNING);
        Attempt success = row(1, 2, AttemptStatus.SUCCESS);
        Attempt failure = row(2, 1, AttemptStatus.FAILURE);
        Attempt aborted = row(2, 2, AttemptStatus.ABORTED);
        when(attempts.findByParticipantIdOrderByStageNoAscAttemptNoAsc(participantId))
                .thenReturn(List.of(running, success, failure, aborted));
        when(attempts.findByParticipantIdAndStageNoOrderByAttemptNoAsc(participantId, 2)).thenReturn(List.of(failure, aborted));
        when(handOver.bestAttemptIds(participantId)).thenReturn(Set.of(success.getId()));

        List<AttemptDto> all = reader.list(participantId, null);

        assertThat(all).extracting(AttemptDto::attemptNo).containsExactly(1, 2, 1, 2);
        assertThat(all).extracting(AttemptDto::stageNo).containsExactly(1, 1, 2, 2);
        assertThat(all).extracting(AttemptDto::best).containsExactly(false, true, false, false);
        assertThat(all).extracting(AttemptDto::modelRevision).containsOnly(3);
        assertThat(all).extracting(AttemptDto::modelId).containsOnly(modelId);
        verify(models, times(1)).snapshot(participantId, modelId);

        AttemptDto r = all.get(0);
        assertThat(r.status()).isEqualTo(AttemptStatus.RUNNING);
        assertThat(r.endReason()).isNull();
        assertThat(r.finishedAt()).isNull();
        assertThat(r.steps()).isEqualTo(4);
        assertThat(r.qualityScore()).isNull();
        assertThat(r.speedScore()).isNull();
        assertThat(r.combinedScore()).isNull();
        assertThat(r.simulatedTicks()).isNull();
        AttemptDto s = all.get(1);
        assertThat(s.endReason()).isEqualTo(AttemptEndReason.GOAL);
        assertThat(s.finishedAt()).isEqualTo(Instant.parse("2026-12-14T10:01:00Z"));
        assertThat(s.qualityScore()).isEqualByComparingTo("88.000");
        assertThat(s.speedScore()).isEqualByComparingTo("100.000");
        assertThat(s.combinedScore()).isEqualByComparingTo("94.000");
        assertThat(s.simulatedTicks()).isEqualTo(9);
        assertThat(s.dangerousDecisions()).isEqualTo(2);
        assertThat(s.mistakes()).isEqualTo(2);
        assertThat(s.coinsEarned()).isEqualTo(60);
        assertThat(s.rewardSum()).isEqualTo(0.74);
        AttemptDto f = all.get(2);
        assertThat(f.endReason()).isEqualTo(AttemptEndReason.LOOP);
        assertThat(f.qualityScore()).isNull();
        assertThat(f.speedScore()).isNull();
        assertThat(f.combinedScore()).isEqualByComparingTo("0.000");
        assertThat(f.collisions()).isEqualTo(1);
        assertThat(f.coinsEarned()).isEqualTo(20);
        AttemptDto a = all.get(3);
        assertThat(a.status()).isEqualTo(AttemptStatus.ABORTED);
        assertThat(a.endReason()).isEqualTo(AttemptEndReason.STAGE_CLOSED);
        assertThat(a.combinedScore()).isNull();
        assertThat(a.coinsEarned()).isZero();

        assertThat(reader.list(participantId, 2)).extracting(AttemptDto::id).containsExactly(failure.getId(), aborted.getId());
        verify(attempts, times(1)).findByParticipantIdOrderByStageNoAscAttemptNoAsc(participantId);
    }

    @Test
    @DisplayName("T32 the replay carries the initial state of the run, scene, minimum ticks, digest, interval and the ordered steps; a foreign attempt is ATTEMPT_NOT_FOUND")
    void replay_returnsTheCompleteRecordOfTheOwnAttemptOnly() {
        // red when the attempt is looked up by id only (the foreign participant would read it)
        Attempt attempt = row(1, 1, AttemptStatus.SUCCESS);
        UUID attemptId = attempt.getId();
        UUID stranger = UUID.randomUUID();
        List<AttemptStep> rows = new ArrayList<>();
        SimulationState state = runner.start(world, 1001L, 1);
        ModelSnapshot model = ReferenceModels.ref().snapshot();
        for (int i = 0; i < 3; i++) {
            SimulationStep step = runner.advance(world, model, state);
            rows.add(AttemptMapper.newStep(attemptId, step, json));
            state = step.after();
        }
        ModelDto modelDto = new ModelDto(modelId, 3, null, null, 1, ModelOrigin.INITIAL, ReferenceModels.ref().architecture(),
                ReferenceModels.ref().parameters(), "f".repeat(64), AttemptTestData.NOW);
        when(attempts.findByIdAndParticipantId(attemptId, participantId)).thenReturn(java.util.Optional.of(attempt));
        when(attempts.findById(attemptId)).thenReturn(java.util.Optional.of(attempt));
        when(attempts.findByIdAndParticipantId(attemptId, stranger)).thenReturn(java.util.Optional.empty());
        when(steps.findByIdAttemptIdOrderByIdStepNoAsc(attemptId)).thenReturn(rows);
        when(models.get(participantId, modelId)).thenReturn(modelDto);
        when(handOver.bestAttemptIds(participantId)).thenReturn(Set.of(attemptId));

        AttemptReplay replay = reader.replay(participantId, attemptId);

        assertThat(replay.attempt().id()).isEqualTo(attemptId);
        assertThat(replay.attempt().best()).isTrue();
        assertThat(replay.attempt().modelRevision()).isEqualTo(3);
        assertThat(replay.model()).isSameAs(modelDto);
        assertThat(replay.worldKey()).isEqualTo(AttemptTestData.WORLD_KEY);
        assertThat(replay.worldVersion()).isEqualTo(AttemptTestData.WORLD_VERSION);
        assertThat(replay.environmentSeed()).isEqualTo(1001L);
        assertThat(replay.environmentDigest()).isEqualTo(attempt.getEnvironmentDigest());
        assertThat(replay.tickIntervalMs()).isEqualTo(400);
        assertThat(replay.theoreticalMinTicks()).isEqualTo(world.theoreticalMinTicks(1001L, 1));
        assertThat(replay.scene()).isEqualTo(world.scene(1001L, 1));
        assertThat(replay.initialState().tick()).isZero();
        assertThat(replay.initialState().data()).isEqualTo(world.initialState(1001L, 1, RunMode.SCORED).data());
        assertThat(replay.steps()).extracting(step -> step.stepNo()).containsExactly(1, 2, 3);
        assertThat(replay.steps().get(0).action()).isEqualTo(rows.get(0).getAction());
        assertThat(replay.steps().get(2).state().tick()).isEqualTo(3);

        assertThatThrownBy(() -> reader.replay(stranger, attemptId)).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.code()).isEqualTo(ProblemCode.ATTEMPT_NOT_FOUND));
        verify(steps, times(1)).findByIdAttemptIdOrderByIdStepNoAsc(any());
    }

    @Test
    @DisplayName("T65 the active attempt is the RUNNING row with its step count and last state; none when nothing runs")
    void active_returnsTheRunningRowOnly() {
        // red when the step count is reported as 0 (the pupil's reconnect would restart the animation)
        Attempt running = row(1, 1, AttemptStatus.RUNNING);
        running.setCurrentState(AttemptTestData.state(4, false));
        when(attempts.findByParticipantIdAndStatus(participantId, AttemptStatus.RUNNING)).thenReturn(java.util.Optional.of(running));

        ActiveAttemptDto active = reader.active(participantId).orElseThrow();

        assertThat(active.id()).isEqualTo(running.getId());
        assertThat(active.stepNo()).isEqualTo(4);
        assertThat(active.state().tick()).isEqualTo(4);
        assertThat(active.stageNo()).isEqualTo(1);
        assertThat(active.attemptNo()).isEqualTo(1);
        assertThat(active.modelId()).isEqualTo(modelId);
        assertThat(reader.active(UUID.randomUUID())).isEmpty();
        verify(steps, never()).findByIdAttemptIdOrderByIdStepNoAsc(any());
    }
}
