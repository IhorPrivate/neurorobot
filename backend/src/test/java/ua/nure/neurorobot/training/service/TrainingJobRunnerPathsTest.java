package ua.nure.neurorobot.training.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;
import org.mockito.ArgumentCaptor;
import ua.nure.neurorobot.ai.EpisodeSummary;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.training.dto.TrainingProgressData;
import ua.nure.neurorobot.ai.LearningAlgorithm;
import ua.nure.neurorobot.ai.ModelArchitecture;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.ai.TrainingCheckpoint;
import ua.nure.neurorobot.ai.TrainingListener;
import ua.nure.neurorobot.training.dto.TrainingEpisodeDto;
import ua.nure.neurorobot.models.service.ModelQuery;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionWorld;
import ua.nure.neurorobot.training.config.TrainingProperties;
import ua.nure.neurorobot.training.dto.TrainingJobStatus;
import ua.nure.neurorobot.training.model.TrainingJob;
import ua.nure.neurorobot.training.repository.TrainingEpisodeSummaryRepository;
import ua.nure.neurorobot.training.repository.TrainingJobRepository;
import ua.nure.neurorobot.worlds.robotics.RoboticsWorld;
import ua.nure.neurorobot.worlds.sdk.StrategyProfile;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;
import ua.nure.neurorobot.worlds.service.WorldRegistry;

/** Row U34: the entry and exit paths of the runner, with a stub algorithm. */
class TrainingJobRunnerPathsTest {

    private static final int REQUESTED = 30;

    private final RoboticsWorld world = new RoboticsWorld();
    private final JsonMapper mapper = JsonMapper.builder().build();
    private final UUID jobId = UUID.randomUUID();
    private final UUID participantId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private final UUID modelId = UUID.randomUUID();

    private final TrainingJobRepository jobs = mock(TrainingJobRepository.class);
    private final TrainingEpisodeSummaryRepository episodeRepository = mock(TrainingEpisodeSummaryRepository.class);
    private final JobStore store = mock(JobStore.class);
    private final JobFinaliser finaliser = mock(JobFinaliser.class);
    private final StopFlags flags = new StopFlags();
    private final SessionQuery sessions = mock(SessionQuery.class);
    private final WorldRegistry worlds = mock(WorldRegistry.class);
    private final ModelQuery models = mock(ModelQuery.class);
    private final RealtimePublisher publisher = mock(RealtimePublisher.class);
    private final LearningAlgorithm algorithm = mock(LearningAlgorithm.class);

    private TrainingJob job;
    private ClaimedJob claimed;
    private ModelArchitecture arch;
    private ModelParameters parameters;

    @BeforeEach
    void setUp() {
        arch = new ModelArchitecture(1, List.of("wall_ahead"), List.of("MOVE_FORWARD"), List.of());
        parameters = new ModelParameters(1, List.of(), List.of());
        StrategyProfile profile = JobConfigs.strategy(world.manifest(), TrainingStrategy.EXPLORER);
        job = new TrainingJob();
        ReflectionTestUtils.setField(job, "id", jobId);
        job.setParticipantId(participantId);
        job.setStageNo(1);
        job.setInputModelId(modelId);
        job.setPackKey("train.demo");
        job.setStrategy(TrainingStrategy.EXPLORER);
        job.setStatus(TrainingJobStatus.RUNNING);
        job.setRequestedEpisodes(REQUESTED);
        job.setSeed(7L);
        job.setConfig(JobConfigs.toJson(JobConfigs.build(world.manifest(), world.manifest().levels().get(0), profile, REQUESTED), mapper));
        claimed = new ClaimedJob(jobId, participantId, sessionId, true);

        when(algorithm.key()).thenReturn("dqn-simple");
        when(jobs.findById(jobId)).thenAnswer(inv -> Optional.ofNullable(job));
        when(episodeRepository.findByIdJobIdOrderByIdEpisodeNoAsc(jobId)).thenReturn(List.of());
        when(sessions.world(sessionId)).thenReturn(new SessionWorld("robotics", "1.0.0", 1L));
        when(worlds.get("robotics", "1.0.0")).thenReturn(world);
        when(models.snapshot(participantId, modelId)).thenReturn(new ModelSnapshot(modelId, 1, null, arch, parameters, ""));
    }

    private TrainingJobRunner runner() {
        return new TrainingJobRunner(jobs, episodeRepository, store, finaliser, flags, sessions, worlds, models, List.of(algorithm),
                publisher, new TrainingProperties(2, 1000L, 0L, 5000L), mapper, Clock.fixed(Instant.parse("2026-12-14T10:00:00Z"), ZoneOffset.UTC),
                () -> 0L);
    }

    private TrainingCheckpoint checkpoint(int completed) {
        return new TrainingCheckpoint(arch, parameters, Map.of(), completed, "");
    }

    private void trains(Answer<TrainingCheckpoint> answer) {
        doAnswer(answer).when(algorithm).train(any(), anyInt(), any(), any(), any(), anyLong(), any(), any(), any());
    }

    private void neverTrained() {
        verify(algorithm, never()).train(any(), anyInt(), any(), any(), any(), anyLong(), any(), any(), any());
    }

    @Test
    @DisplayName("U34 a job that is gone or no longer RUNNING is not trained, not settled, and its stop flag is taken")
    void U34_goneOrNotRunning() {
        // red when the runner trains a job that was cancelled between the claim and the start
        flags.request(jobId, StopReason.SHUTDOWN);
        job.setStatus(TrainingJobStatus.CANCELLED);

        runner().run(claimed);

        assertThat(flags.peek(jobId)).isEqualTo(StopReason.NONE);
        neverTrained();
        verifyNoInteractions(finaliser, store);

        flags.request(jobId, StopReason.PAUSE);
        job = null;

        runner().run(claimed);

        assertThat(flags.peek(jobId)).isEqualTo(StopReason.NONE);
        neverTrained();
        verifyNoInteractions(finaliser, store);
    }

    @Test
    @DisplayName("U34 a job that is not runnable or has all its episodes is finalised without a train call")
    void U34_finalisedWithoutTraining() {
        // red when train is called for a stage that is closed or for a job that is complete
        runner().run(new ClaimedJob(jobId, participantId, sessionId, false));
        verify(finaliser).finalise(participantId, jobId, StopReason.NONE, TrainError.NONE);

        job.setCompletedEpisodes(REQUESTED);
        runner().run(claimed);

        neverTrained();
        verify(finaliser, org.mockito.Mockito.times(2)).finalise(participantId, jobId, StopReason.NONE, TrainError.NONE);
    }

    @Test
    @DisplayName("U34 a SHUTDOWN flag settles the job back with settleNonFinal and does not finalise it")
    void U34_shutdownSettles() {
        // red when SHUTDOWN is handled like a final stop
        trains(inv -> {
            flags.request(jobId, StopReason.SHUTDOWN);
            return checkpoint(10);
        });
        when(store.settleNonFinal(jobId, StopReason.SHUTDOWN)).thenReturn(SettleResult.WRITTEN);

        runner().run(claimed);

        verify(store).settleNonFinal(jobId, StopReason.SHUTDOWN);
        verifyNoInteractions(finaliser);
        assertThat(flags.peek(jobId)).isEqualTo(StopReason.NONE);
    }

    @Test
    @DisplayName("U34 NEEDS_FINAL after a PAUSE finalises the job with the stop reason")
    void U34_needsFinal() {
        // red when NEEDS_FINAL is ignored: the job stays RUNNING with no worker
        trains(inv -> {
            flags.request(jobId, StopReason.PAUSE);
            return checkpoint(10);
        });
        when(store.settleNonFinal(jobId, StopReason.PAUSE)).thenReturn(SettleResult.NEEDS_FINAL);

        runner().run(claimed);

        verify(finaliser).finalise(participantId, jobId, StopReason.PAUSE, TrainError.NONE);
    }

    @Test
    @DisplayName("U34 a PAUSE at the last episode finalises the job instead of settling it; an error beats the PAUSE flag")
    void U34_lastEpisodeAndErrorBeatPause() {
        // red when a finished job is parked as PAUSED, or an error is parked instead of failed
        trains(inv -> {
            flags.request(jobId, StopReason.PAUSE);
            return checkpoint(REQUESTED);
        });

        runner().run(claimed);

        verify(finaliser).finalise(participantId, jobId, StopReason.PAUSE, TrainError.NONE);
        verify(store, never()).settleNonFinal(any(), any());

        trains(inv -> {
            flags.request(jobId, StopReason.PAUSE);
            throw new IllegalStateException("boom");
        });

        runner().run(claimed);

        verify(finaliser).finalise(participantId, jobId, StopReason.PAUSE, TrainError.INTERNAL);
        verify(store, never()).settleNonFinal(any(), any());
    }

    @Test
    @DisplayName("U34 a job that is already final or gone after the train call is not finalised again")
    void U34_alreadySettledAfterTheRun() {
        // red when the runner finalises without looking at the row: a cancelled job would be settled twice
        trains(inv -> {
            job.setStatus(TrainingJobStatus.CANCELLED);
            return checkpoint(REQUESTED);
        });

        runner().run(claimed);

        verifyNoInteractions(finaliser);

        job.setStatus(TrainingJobStatus.RUNNING);
        trains(inv -> {
            job = null;
            return checkpoint(REQUESTED);
        });

        runner().run(claimed);

        verifyNoInteractions(finaliser);
    }

    @Test
    @DisplayName("U41 the run listener keeps the episodes a checkpoint does not cover yet, and a refused write sets the stop")
    void U41_listenerBuffer() {
        // red when the buffer is cleared on every checkpoint: episode 2 would never be stored
        when(store.writeCheckpoint(eq(jobId), any(TrainingCheckpoint.class), anyList(), anyLong())).thenReturn(true, true, false);
        java.util.concurrent.atomic.AtomicBoolean stopAfterRefusal = new java.util.concurrent.atomic.AtomicBoolean();
        trains(inv -> {
            TrainingListener listener = inv.getArgument(7);
            java.util.function.BooleanSupplier stop = inv.getArgument(8);
            listener.onEpisode(new EpisodeSummary(1, 1.0, 5, true, 0.9));
            listener.onEpisode(new EpisodeSummary(2, 2.0, 6, false, 0.8));
            listener.onCheckpoint(checkpoint(1));
            listener.onCheckpoint(checkpoint(2));
            assertThat(stop.getAsBoolean()).isFalse();
            listener.onEpisode(new EpisodeSummary(3, 3.0, 7, true, 0.7));
            listener.onCheckpoint(checkpoint(3));
            stopAfterRefusal.set(stop.getAsBoolean());
            return checkpoint(3);
        });

        runner().run(claimed);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<TrainingEpisodeDto>> pending = (ArgumentCaptor<List<TrainingEpisodeDto>>) (ArgumentCaptor<?>) ArgumentCaptor.forClass(List.class);
        verify(store, org.mockito.Mockito.times(3)).writeCheckpoint(eq(jobId), any(TrainingCheckpoint.class), pending.capture(), anyLong());
        assertThat(pending.getAllValues().get(0)).extracting(TrainingEpisodeDto::episodeNo).containsExactly(1, 2);
        assertThat(pending.getAllValues().get(1)).extracting(TrainingEpisodeDto::episodeNo).containsExactly(2);
        assertThat(pending.getAllValues().get(2)).extracting(TrainingEpisodeDto::episodeNo).containsExactly(3);
        assertThat(stopAfterRefusal.get()).isTrue();
    }

    private void episodes(TrainingListener listener, int from, int to) {
        for (int no = from; no <= to; no++) {
            listener.onEpisode(new EpisodeSummary(no, no, 5, no % 2 == 0, 0.5));
        }
    }

    private List<TrainingProgressData> published() {
        @SuppressWarnings("unchecked")
        ArgumentCaptor<RealtimeMessage> messages = ArgumentCaptor.forClass(RealtimeMessage.class);
        verify(publisher, org.mockito.Mockito.atLeast(0)).publishAfterCommit(messages.capture());
        return messages.getAllValues().stream().map(m -> (TrainingProgressData) m.data()).toList();
    }

    @Test
    @DisplayName("U43 no episode event after a stop request (PAUSE, SESSION_ENDED) or after a refused checkpoint")
    void U43_noProgressAfterAStop() {
        // red when onEpisode publishes directly instead of through runUnlessRequested
        for (StopReason reason : new StopReason[] {StopReason.PAUSE, StopReason.SESSION_ENDED}) {
            org.mockito.Mockito.clearInvocations(publisher);
            job.setStatus(TrainingJobStatus.RUNNING);
            trains(inv -> {
                TrainingListener listener = inv.getArgument(7);
                episodes(listener, 1, 5);
                flags.request(jobId, reason);
                episodes(listener, 6, 10);
                return checkpoint(10);
            });

            runner().run(claimed);

            List<TrainingProgressData> sent = published();
            assertThat(sent).as(reason.name()).hasSize(1);
            assertThat(sent.get(0).window().fromEpisode()).isEqualTo(1);
            assertThat(sent.get(0).window().toEpisode()).isEqualTo(5);
        }

        org.mockito.Mockito.clearInvocations(publisher);
        job.setStatus(TrainingJobStatus.RUNNING);
        when(store.writeCheckpoint(eq(jobId), any(TrainingCheckpoint.class), anyList(), anyLong())).thenReturn(false);
        trains(inv -> {
            TrainingListener listener = inv.getArgument(7);
            episodes(listener, 1, 5);
            listener.onCheckpoint(checkpoint(5));
            episodes(listener, 6, 10);
            return checkpoint(10);
        });

        runner().run(claimed);

        List<TrainingProgressData> sent = published();
        assertThat(sent).hasSize(1);
        assertThat(sent.get(0).window().toEpisode()).isEqualTo(5);
    }
}
