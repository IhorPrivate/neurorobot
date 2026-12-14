package ua.nure.neurorobot.training.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.ai.DenseModelFactory;
import ua.nure.neurorobot.ai.DqnTrainer;
import ua.nure.neurorobot.ai.EpisodeSummary;
import ua.nure.neurorobot.ai.LearningAlgorithm;
import ua.nure.neurorobot.ai.ModelArchitecture;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.ai.ParameterTensor;
import ua.nure.neurorobot.ai.TrainingCheckpoint;
import ua.nure.neurorobot.ai.TrainingConfig;
import ua.nure.neurorobot.ai.TrainingListener;
import ua.nure.neurorobot.models.service.ModelQuery;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionWorld;
import ua.nure.neurorobot.training.config.TrainingProperties;
import ua.nure.neurorobot.training.dto.TrainingEpisodeDto;
import ua.nure.neurorobot.training.dto.TrainingJobStatus;
import ua.nure.neurorobot.training.model.TrainingEpisodeSummary;
import ua.nure.neurorobot.training.model.TrainingJob;
import ua.nure.neurorobot.training.repository.TrainingEpisodeSummaryRepository;
import ua.nure.neurorobot.training.repository.TrainingJobRepository;
import ua.nure.neurorobot.worlds.robotics.RoboticsWorld;
import ua.nure.neurorobot.worlds.sdk.ActionKey;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.StrategyProfile;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.service.WorldRegistry;

/** Rows U19 to U23: the runner with the real DqnTrainer and an in-memory job store. */
class TrainingJobRunnerTest {

    private static final Instant NOW = Instant.parse("2026-12-14T10:00:00Z");
    private static final long SEED = 424242L;
    private static final int REQUESTED = 30;

    private final RoboticsWorld world = new RoboticsWorld();
    private final JsonMapper mapper = JsonMapper.builder().build();
    private final UUID jobId = UUID.randomUUID();
    private final UUID participantId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private final UUID modelId = UUID.randomUUID();
    private final Map<Integer, TrainingEpisodeSummary> rows = new TreeMap<>();
    private final AtomicLong nanos = new AtomicLong();
    private final AtomicLong lastSpent = new AtomicLong(-1);

    private final TrainingJobRepository jobs = mock(TrainingJobRepository.class);
    private final TrainingEpisodeSummaryRepository episodeRepository = mock(TrainingEpisodeSummaryRepository.class);
    private final JobStore store = mock(JobStore.class);
    private final JobFinaliser finaliser = mock(JobFinaliser.class);
    private final StopFlags flags = new StopFlags();
    private final SessionQuery sessions = mock(SessionQuery.class);
    private final WorldRegistry worlds = mock(WorldRegistry.class);
    private final ModelQuery models = mock(ModelQuery.class);
    private final RealtimePublisher publisher = mock(RealtimePublisher.class);

    private TrainingJob job;
    private ModelSnapshot model;
    private StrategyProfile profile;
    private LevelDefinition level;
    private ClaimedJob claimed;
    private org.mockito.stubbing.Answer<Boolean> checkpointWriter;
    private final java.util.concurrent.atomic.AtomicBoolean refuseCheckpoints = new java.util.concurrent.atomic.AtomicBoolean();

    /** The real trainer behind hooks: counts calls, remembers its arguments, can act after an episode or fail. */
    private final class Hook implements LearningAlgorithm {
        final DqnTrainer delegate = new DqnTrainer();
        int calls;
        int episodes;
        TrainingConfig lastConfig;
        TrainingCheckpoint lastResume;
        Consumer<EpisodeSummary> afterEpisode;
        RuntimeException failure;
        String key = "dqn-simple";

        @Override
        public String key() {
            return key;
        }

        @Override
        public TrainingCheckpoint train(WorldAdapter w, int stage, ModelSnapshot start, StrategyProfile strategy, TrainingConfig config,
                long seed, TrainingCheckpoint resumeFrom, TrainingListener listener, BooleanSupplier stop) {
            calls++;
            lastConfig = config;
            lastResume = resumeFrom;
            if (failure != null) {
                throw failure;
            }
            TrainingListener wrapped = new TrainingListener() {
                @Override
                public void onEpisode(EpisodeSummary summary) {
                    episodes++;
                    listener.onEpisode(summary);
                    if (afterEpisode != null) {
                        afterEpisode.accept(summary);
                    }
                }

                @Override
                public void onCheckpoint(TrainingCheckpoint checkpoint) {
                    listener.onCheckpoint(checkpoint);
                }
            };
            return delegate.train(w, stage, start, strategy, config, seed, resumeFrom, wrapped, stop);
        }
    }

    private final Hook hook = new Hook();

    @BeforeEach
    void setUp() {
        level = world.manifest().levels().get(0);
        profile = JobConfigs.strategy(world.manifest(), TrainingStrategy.EXPLORER);
        DenseModelFactory factory = new DenseModelFactory();
        List<String> actionKeys = world.manifest().actions().stream().map(ActionKey::key).toList();
        ModelArchitecture arch = factory.architecture(level.baseObservationKeys(), actionKeys, List.of());
        model = new ModelSnapshot(modelId, 1, null, arch,
                factory.initialise(arch, 3L, world.manifest().trainingDefaults().initWeightRange()), "");

        job = new TrainingJob();
        ReflectionTestUtils.setField(job, "id", jobId);
        job.setParticipantId(participantId);
        job.setStageNo(1);
        job.setInputModelId(modelId);
        job.setPackKey("train.demo");
        job.setStrategy(TrainingStrategy.EXPLORER);
        job.setStatus(TrainingJobStatus.RUNNING);
        job.setRequestedEpisodes(REQUESTED);
        job.setSeed(SEED);
        job.setConfig(JobConfigs.toJson(JobConfigs.build(world.manifest(), level, profile, REQUESTED), mapper));
        claimed = new ClaimedJob(jobId, participantId, sessionId, true);

        when(jobs.findById(jobId)).thenAnswer(inv -> Optional.of(job));
        when(episodeRepository.findByIdJobIdOrderByIdEpisodeNoAsc(jobId)).thenAnswer(inv -> new ArrayList<>(rows.values()));
        when(sessions.world(sessionId)).thenReturn(new SessionWorld("robotics", "1.0.0", 1L));
        when(worlds.get("robotics", "1.0.0")).thenReturn(world);
        when(models.snapshot(participantId, modelId)).thenReturn(model);
        checkpointWriter = inv -> {
            if (job.getStatus() != TrainingJobStatus.RUNNING) {
                return false;
            }
            TrainingCheckpoint checkpoint = inv.getArgument(1);
            List<TrainingEpisodeDto> pending = inv.getArgument(2);
            long spent = inv.getArgument(3);
            for (TrainingEpisodeDto episode : pending) {
                if (episode.episodeNo() > job.getCompletedEpisodes() && episode.episodeNo() <= checkpoint.completedEpisodes()) {
                    rows.put(episode.episodeNo(), TrainingJobMapper.row(jobId, episode, NOW));
                }
            }
            lastSpent.set(spent);
            job.setConfig(JobConfigs.toJson(JobConfigs.withSpentMs(JobConfigs.fromJson(job.getConfig(), mapper), spent), mapper));
            job.setCheckpoint(checkpoint);
            job.setCompletedEpisodes(checkpoint.completedEpisodes());
            return true;
        };
        when(store.writeCheckpoint(eq(jobId), any(TrainingCheckpoint.class), anyList(), anyLong()))
                .thenAnswer(inv -> refuseCheckpoints.get() ? Boolean.FALSE : checkpointWriter.answer(inv));
        when(store.settleNonFinal(eq(jobId), any(StopReason.class))).thenAnswer(inv -> {
            job.setStatus(inv.getArgument(1) == StopReason.PAUSE ? TrainingJobStatus.PAUSED : TrainingJobStatus.QUEUED);
            return SettleResult.WRITTEN;
        });
        doAnswer(inv -> {
            job.setStatus(job.getCompletedEpisodes() >= job.getRequestedEpisodes()
                    ? TrainingJobStatus.COMPLETED : TrainingJobStatus.FAILED);
            return null;
        }).when(finaliser).finalise(eq(participantId), eq(jobId), any(StopReason.class), any(TrainError.class));
    }

    private TrainingJobRunner runner() {
        return new TrainingJobRunner(jobs, episodeRepository, store, finaliser, flags, sessions, worlds, models, List.of(hook),
                publisher, new TrainingProperties(2, 1000L, 0L, 5000L), mapper, Clock.fixed(NOW, ZoneOffset.UTC), nanos::get);
    }

    private static boolean sameParameters(ModelParameters a, ModelParameters b) {
        if (a.weights().size() != b.weights().size() || a.biases().size() != b.biases().size()) {
            return false;
        }
        for (int k = 0; k < a.weights().size(); k++) {
            ParameterTensor x = a.weights().get(k);
            ParameterTensor y = b.weights().get(k);
            if (!Arrays.equals(x.values(), y.values()) || !Arrays.equals(a.biases().get(k), b.biases().get(k))) {
                return false;
            }
        }
        return true;
    }

    private List<TrainingEpisodeDto> storedEpisodes() {
        return TrainingJobMapper.episodes(new ArrayList<>(rows.values()));
    }

    @Test
    @DisplayName("U19 pause at episode 7, settle PAUSED, run again: parameters bitwise equal to an uninterrupted run, rows 1..30 once")
    void U19_pauseAndResume_equalsAnUninterruptedRun() {
        // red when the runner passes the input model instead of the checkpoint on resume: the parameters differ
        List<EpisodeSummary> reference = new ArrayList<>();
        TrainingCheckpoint expected = new DqnTrainer().train(world, 1, model, profile,
                JobConfigs.fromJson(job.getConfig(), mapper).training(), SEED, null, new TrainingListener() {
                    @Override
                    public void onEpisode(EpisodeSummary summary) {
                        reference.add(summary);
                    }

                    @Override
                    public void onCheckpoint(TrainingCheckpoint checkpoint) {
                    }
                }, () -> false);
        hook.afterEpisode = summary -> {
            if (summary.episodeNo() == 7) {
                flags.request(jobId, StopReason.PAUSE);
            }
        };

        runner().run(claimed);

        assertThat(job.getStatus()).isEqualTo(TrainingJobStatus.PAUSED);
        assertThat(job.getCompletedEpisodes()).isEqualTo(7);
        assertThat(rows.keySet()).containsExactlyElementsOf(java.util.stream.IntStream.rangeClosed(1, 7).boxed().toList());
        assertThat(hook.lastResume).isNull();

        job.setStatus(TrainingJobStatus.RUNNING);
        hook.afterEpisode = null;
        runner().run(claimed);

        assertThat(hook.lastResume).isNotNull();
        assertThat(hook.lastResume.completedEpisodes()).isEqualTo(7);
        assertThat(job.getStatus()).isEqualTo(TrainingJobStatus.COMPLETED);
        assertThat(job.getCompletedEpisodes()).isEqualTo(REQUESTED);
        assertThat(sameParameters(job.getCheckpoint().parameters(), expected.parameters())).isTrue();
        assertThat(job.getCheckpoint().prngState()).isEqualTo(expected.prngState());
        assertThat(rows.keySet()).containsExactlyElementsOf(java.util.stream.IntStream.rangeClosed(1, REQUESTED).boxed().toList());
        assertThat(storedEpisodes()).isEqualTo(reference.stream().map(TrainingJobMapper::episode).toList());
        verify(finaliser).finalise(participantId, jobId, StopReason.NONE, TrainError.NONE);
    }

    @Test
    @DisplayName("U20 writeCheckpoint returning false (job cancelled) stops the run and the runner calls no finalise")
    void U20_checkpointRefused_stopsTheRun() {
        // red when the return value of writeCheckpoint is ignored: all 30 episodes would run
        hook.afterEpisode = summary -> {
            if (summary.episodeNo() == 4) {
                job.setStatus(TrainingJobStatus.CANCELLED);
            }
        };

        runner().run(claimed);

        assertThat(hook.episodes).isEqualTo(10);
        assertThat(rows).isEmpty();
        verifyNoInteractions(finaliser);
        verify(store, never()).settleNonFinal(any(), any());
    }

    @Test
    @DisplayName("U21 the config has timeLimitMs = limit - spentMs, spentMs grows by the measured time, and a used-up budget settles without train")
    void U21_timeBudget() {
        // red when the full limit is passed to train
        long limit = JobConfigs.fromJson(job.getConfig(), mapper).training().timeLimitMs();
        job.setConfig(JobConfigs.toJson(JobConfigs.withSpentMs(JobConfigs.fromJson(job.getConfig(), mapper), 5_000L), mapper));
        hook.afterEpisode = summary -> nanos.addAndGet(100_000_000L);

        runner().run(claimed);

        assertThat(hook.lastConfig.timeLimitMs()).isEqualTo(limit - 5_000L);
        assertThat(lastSpent.get()).isEqualTo(5_000L + REQUESTED * 100L);
        assertThat(JobConfigs.fromJson(job.getConfig(), mapper).spentMs()).isEqualTo(5_000L + REQUESTED * 100L);
        assertThat(job.getCompletedEpisodes()).isEqualTo(REQUESTED);

        // a fresh job whose budget is used up
        job.setStatus(TrainingJobStatus.RUNNING);
        job.setCompletedEpisodes(0);
        job.setCheckpoint(null);
        rows.clear();
        job.setConfig(JobConfigs.toJson(JobConfigs.withSpentMs(JobConfigs.fromJson(job.getConfig(), mapper), limit), mapper));
        int callsBefore = hook.calls;

        runner().run(claimed);

        assertThat(hook.calls).isEqualTo(callsBefore);
        verify(finaliser, org.mockito.Mockito.times(2)).finalise(participantId, jobId, StopReason.NONE, TrainError.NONE);
    }

    @Test
    @DisplayName("U22 ArithmeticException finalises with NON_FINITE, IllegalArgumentException and a missing algorithm with INTERNAL; run never throws")
    void U22_failurePaths() {
        // red when both exceptions are caught as INTERNAL
        hook.failure = new ArithmeticException("non-finite parameter");
        assertThatCode(() -> runner().run(claimed)).doesNotThrowAnyException();
        verify(finaliser).finalise(participantId, jobId, StopReason.NONE, TrainError.NON_FINITE);

        hook.failure = new IllegalArgumentException("bad checkpoint");
        job.setStatus(TrainingJobStatus.RUNNING);
        assertThatCode(() -> runner().run(claimed)).doesNotThrowAnyException();
        verify(finaliser).finalise(participantId, jobId, StopReason.NONE, TrainError.INTERNAL);

        hook.failure = null;
        hook.key = "other-algorithm";
        job.setStatus(TrainingJobStatus.RUNNING);
        assertThatCode(() -> runner().run(claimed)).doesNotThrowAnyException();
        verify(finaliser, org.mockito.Mockito.times(2)).finalise(participantId, jobId, StopReason.NONE, TrainError.INTERNAL);

        // the finaliser itself fails: still nothing escapes
        hook.failure = new ArithmeticException("again");
        job.setStatus(TrainingJobStatus.RUNNING);
        doThrow(new IllegalStateException("database down")).when(finaliser).finalise(any(), any(), any(), any());
        assertThatCode(() -> runner().run(claimed)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("U23 rows are written only with checkpoints: a crash after episode 14 leaves 10 rows and completed_episodes 10")
    void U23_crashAfterEpisode14_keepsOnlyTheCheckpointedRows() {
        // red when rows are written in onEpisode: 14 rows would exist
        hook.afterEpisode = summary -> {
            if (summary.episodeNo() == 14) {
                throw new IllegalStateException("simulated crash");
            }
        };

        assertThatCode(() -> runner().run(claimed)).doesNotThrowAnyException();

        assertThat(rows).hasSize(10);
        assertThat(job.getCompletedEpisodes()).isEqualTo(10);
        assertThat(job.getCheckpoint().completedEpisodes()).isEqualTo(10);
        verify(finaliser).finalise(participantId, jobId, StopReason.NONE, TrainError.INTERNAL);
    }

    @Test
    @DisplayName("U44 a checkpoint refused at 20 (row QUEUED or RUNNING again, with or without a PAUSE or SHUTDOWN flag): no finalise, no settle, the flag is taken, the row is not changed")
    void U44_refusedCheckpoint_leavesTheRowToTheOtherTask() {
        // red when a refused checkpoint is settled with finaliseIfUnfinished(NONE, NONE): the job would end with 10 episodes
        record Case(TrainingJobStatus rowStatus, boolean refuseWhileRunning, StopReason flag) {
        }
        List<Case> cases = List.of(new Case(TrainingJobStatus.QUEUED, false, StopReason.NONE),
                new Case(TrainingJobStatus.RUNNING, true, StopReason.NONE),
                new Case(TrainingJobStatus.QUEUED, false, StopReason.PAUSE),
                new Case(TrainingJobStatus.RUNNING, true, StopReason.SHUTDOWN));
        for (Case scenario : cases) {
            job.setStatus(TrainingJobStatus.RUNNING);
            job.setCompletedEpisodes(0);
            job.setCheckpoint(null);
            rows.clear();
            refuseCheckpoints.set(false);
            org.mockito.Mockito.clearInvocations(store, finaliser);
            hook.afterEpisode = summary -> {
                if (summary.episodeNo() == 14) {
                    job.setStatus(scenario.rowStatus());
                    refuseCheckpoints.set(scenario.refuseWhileRunning());
                    if (scenario.flag() != StopReason.NONE) {
                        flags.request(jobId, scenario.flag());
                    }
                }
            };

            runner().run(claimed);

            String name = scenario.toString();
            assertThat(job.getStatus()).as(name).isEqualTo(scenario.rowStatus());
            assertThat(job.getCompletedEpisodes()).as(name).isEqualTo(10);
            assertThat(flags.peek(jobId)).as(name).isEqualTo(StopReason.NONE);
            verifyNoInteractions(finaliser);
            verify(store, never()).settleNonFinal(any(), any());
        }
    }
}
