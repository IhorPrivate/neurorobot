package ua.nure.neurorobot.training.service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.ai.EpisodeSummary;
import ua.nure.neurorobot.ai.LearningAlgorithm;
import ua.nure.neurorobot.ai.ModelSnapshot;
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
import ua.nure.neurorobot.training.dto.TrainingProgressData;
import ua.nure.neurorobot.training.model.TrainingJob;
import ua.nure.neurorobot.training.repository.TrainingEpisodeSummaryRepository;
import ua.nure.neurorobot.training.repository.TrainingJobRepository;
import ua.nure.neurorobot.worlds.sdk.StrategyProfile;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.service.WorldRegistry;

/**
 * Runs one claimed job on the calling worker thread: one {@code train} call from the stored checkpoint, throttled
 * progress, checkpoints through {@link JobStore}, and the settlement after the call. Never throws.
 */
@Service
public class TrainingJobRunner {

    private static final Logger LOG = LoggerFactory.getLogger(TrainingJobRunner.class);
    private static final String LOG_FAILED = "Training job {} failed";

    private final TrainingJobRepository jobs;
    private final TrainingEpisodeSummaryRepository episodes;
    private final JobStore store;
    private final JobFinaliser finaliser;
    private final StopFlags flags;
    private final SessionQuery sessions;
    private final WorldRegistry worlds;
    private final ModelQuery models;
    private final List<LearningAlgorithm> algorithms;
    private final RealtimePublisher publisher;
    private final TrainingProperties properties;
    private final JsonMapper mapper;
    private final Clock clock;
    private final LongSupplier nanoTime;

    /**
     * Production constructor: measures the {@code train} call with {@link System#nanoTime}.
     *
     * @param jobs       job rows
     * @param episodes   episode rows
     * @param store      checkpoints and non-final settlement
     * @param finaliser  final settlement
     * @param flags      stop requests
     * @param sessions   session world
     * @param worlds     world adapters
     * @param models     starting model
     * @param algorithms every learning algorithm bean
     * @param publisher  realtime events
     * @param properties training configuration
     * @param mapper     reads the job config
     * @param clock      application clock
     */
    @Autowired
    public TrainingJobRunner(TrainingJobRepository jobs, TrainingEpisodeSummaryRepository episodes, JobStore store,
                             JobFinaliser finaliser, StopFlags flags, SessionQuery sessions, WorldRegistry worlds,
                             ModelQuery models, List<LearningAlgorithm> algorithms, RealtimePublisher publisher,
                             TrainingProperties properties, JsonMapper mapper, Clock clock) {
        this(jobs, episodes, store, finaliser, flags, sessions, worlds, models, algorithms, publisher, properties, mapper,
                clock, System::nanoTime);
    }

    /**
     * Constructor for tests: the monotonic clock is injected.
     *
     * @param jobs       job rows
     * @param episodes   episode rows
     * @param store      checkpoints and non-final settlement
     * @param finaliser  final settlement
     * @param flags      stop requests
     * @param sessions   session world
     * @param worlds     world adapters
     * @param models     starting model
     * @param algorithms every learning algorithm bean
     * @param publisher  realtime events
     * @param properties training configuration
     * @param mapper     reads the job config
     * @param clock      application clock
     * @param nanoTime   monotonic clock in nanoseconds
     */
    TrainingJobRunner(TrainingJobRepository jobs, TrainingEpisodeSummaryRepository episodes, JobStore store,
                      JobFinaliser finaliser, StopFlags flags, SessionQuery sessions, WorldRegistry worlds,
                      ModelQuery models, List<LearningAlgorithm> algorithms, RealtimePublisher publisher,
                      TrainingProperties properties, JsonMapper mapper, Clock clock, LongSupplier nanoTime) {
        this.jobs = jobs;
        this.episodes = episodes;
        this.store = store;
        this.finaliser = finaliser;
        this.flags = flags;
        this.sessions = sessions;
        this.worlds = worlds;
        this.models = models;
        this.algorithms = List.copyOf(algorithms);
        this.publisher = publisher;
        this.properties = properties;
        this.mapper = mapper;
        this.clock = clock;
        this.nanoTime = nanoTime;
    }

    /**
     * Runs a claimed job to its next stop and settles it. Failures are logged and turned into a failed job; nothing
     * is thrown to the worker thread.
     *
     * @param job the claimed job
     */
    public void run(ClaimedJob job) {
        try {
            execute(job);
        } catch (RuntimeException e) {
            LOG.error(LOG_FAILED, job.jobId(), e);
            settleAfterCrash(job);
        }
    }

    private void execute(ClaimedJob claimed) {
        UUID jobId = claimed.jobId();
        Optional<TrainingJob> found = jobs.findById(jobId);
        if (found.isEmpty() || found.get().getStatus() != TrainingJobStatus.RUNNING) {
            flags.take(jobId);
            return;
        }
        TrainingJob job = found.get();
        JobConfig config = JobConfigs.fromJson(job.getConfig(), mapper);
        long remaining = config.training().timeLimitMs() - config.spentMs();
        if (!claimed.runnable() || remaining <= 0 || job.getCompletedEpisodes() >= job.getRequestedEpisodes()) {
            flags.take(jobId);
            finaliseIfUnfinished(claimed, StopReason.NONE, TrainError.NONE);
            return;
        }

        TrainError error = TrainError.NONE;
        TrainingCheckpoint result = null;
        ProgressThrottle throttle = null;
        AtomicBoolean gone = new AtomicBoolean(false);
        try {
            Optional<LearningAlgorithm> algorithm = algorithms.stream()
                    .filter(candidate -> candidate.key().equals(config.algorithmKey())).findFirst();
            if (algorithm.isEmpty()) {
                throw new IllegalStateException("no learning algorithm for the job");
            }
            SessionWorld sessionWorld = sessions.world(claimed.sessionId());
            WorldAdapter world = worlds.get(sessionWorld.worldKey(), sessionWorld.worldVersion());
            StrategyProfile strategy = JobConfigs.strategy(world.manifest(), job.getStrategy());
            TrainingCheckpoint resume = job.getCheckpoint();
            ModelSnapshot start = resume == null ? models.snapshot(job.getParticipantId(), job.getInputModelId()) : null;
            List<TrainingEpisodeDto> earlier = TrainingJobMapper.episodes(episodes.findByIdJobIdOrderByIdEpisodeNoAsc(jobId));
            throttle = new ProgressThrottle(job.getParticipantId(), jobId, job.getRequestedEpisodes(),
                    world.manifest().trainingLimits().progressEveryEpisodes(), properties.progressMinIntervalMs(),
                    () -> nanoTime.getAsLong() / 1_000_000L, earlier,
                    ProgressThrottle.epsilonAfter(config.training(), earlier.size()));
            TrainingConfig limited = JobConfigs.withTimeLimit(config.training(), remaining);
            long begin = nanoTime.getAsLong();
            RunListener listener = new RunListener(claimed, throttle, config.spentMs(), begin, gone);
            result = algorithm.get().train(world, job.getStageNo(), start, strategy, limited, job.getSeed(), resume,
                    listener, () -> gone.get() || flags.peek(jobId) != StopReason.NONE);
        } catch (ArithmeticException e) {
            error = TrainError.NON_FINITE;
            LOG.warn("Training job {} reached a non-finite value", jobId);
        } catch (RuntimeException e) {
            error = TrainError.INTERNAL;
            LOG.error(LOG_FAILED, jobId, e);
        } finally {
            if (throttle != null) {
                throttle.close();
            }
        }

        StopReason stop = flags.take(jobId);
        if (gone.get()) {
            // a refused checkpoint: the row was changed by someone else (cancelled, or requeued by another task
            // during a rollout) and belongs to them; settling it here would end a job that continues elsewhere
            return;
        }
        int completed = result != null ? result.completedEpisodes() : job.getCompletedEpisodes();
        if (error == TrainError.NONE && completed < job.getRequestedEpisodes()
                && (stop == StopReason.PAUSE || stop == StopReason.SHUTDOWN)) {
            SettleResult settled = store.settleNonFinal(jobId, stop);
            if (settled == SettleResult.NEEDS_FINAL) {
                finaliser.finalise(claimed.participantId(), jobId, stop, error);
            }
            return;
        }
        finaliseIfUnfinished(claimed, stop, error);
    }

    private void finaliseIfUnfinished(ClaimedJob claimed, StopReason stop, TrainError error) {
        Optional<TrainingJob> current = jobs.findById(claimed.jobId());
        if (current.isPresent() && isUnfinished(current.get().getStatus())) {
            finaliser.finalise(claimed.participantId(), claimed.jobId(), stop, error);
        }
    }

    private void settleAfterCrash(ClaimedJob claimed) {
        try {
            flags.take(claimed.jobId());
            finaliseIfUnfinished(claimed, StopReason.NONE, TrainError.INTERNAL);
        } catch (RuntimeException e) {
            LOG.error("Training job {} could not be settled after a failure; start-up recovery will requeue it", claimed.jobId(), e);
        }
    }

    private static boolean isUnfinished(TrainingJobStatus status) {
        return status == TrainingJobStatus.QUEUED || status == TrainingJobStatus.RUNNING || status == TrainingJobStatus.PAUSED;
    }

    /** Callbacks of one {@code train} call, on the worker thread. */
    private final class RunListener implements TrainingListener {

        private final ClaimedJob claimed;
        private final ProgressThrottle throttle;
        private final long spentBefore;
        private final long begin;
        private final AtomicBoolean gone;
        private final List<TrainingEpisodeDto> pending = new ArrayList<>();

        RunListener(ClaimedJob claimed, ProgressThrottle throttle, long spentBefore, long begin, AtomicBoolean gone) {
            this.claimed = claimed;
            this.throttle = throttle;
            this.spentBefore = spentBefore;
            this.begin = begin;
            this.gone = gone;
        }

        @Override
        public void onEpisode(EpisodeSummary summary) {
            TrainingEpisodeDto episode = TrainingJobMapper.episode(summary);
            pending.add(episode);
            if (gone.get()) {
                return;
            }
            Optional<TrainingProgressData> due = throttle.offer(episode, summary.epsilon());
            // atomic with the stop flag: no episode progress after a stop was requested, so none can follow the
            // job's training.finished (sent after commit, after the flag is raised) or its PAUSED status
            due.ifPresent(data -> flags.runUnlessRequested(claimed.jobId(),
                    () -> publisher.publishAfterCommit(ProgressThrottle.message(claimed.sessionId(), data))));
        }

        @Override
        public void onCheckpoint(TrainingCheckpoint checkpoint) {
            long spent = spentBefore + (nanoTime.getAsLong() - begin) / 1_000_000L;
            if (store.writeCheckpoint(claimed.jobId(), checkpoint, List.copyOf(pending), spent)) {
                pending.removeIf(episode -> episode.episodeNo() <= checkpoint.completedEpisodes());
            } else {
                gone.set(true);
            }
        }
    }
}
