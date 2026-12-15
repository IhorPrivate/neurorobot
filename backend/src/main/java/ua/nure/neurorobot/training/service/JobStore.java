package ua.nure.neurorobot.training.service;

import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.ai.TrainingCheckpoint;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.service.SessionClock;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionState;
import ua.nure.neurorobot.training.dto.TrainingEpisodeDto;
import ua.nure.neurorobot.training.dto.TrainingJobStatus;
import ua.nure.neurorobot.training.dto.TrainingProgressData;
import ua.nure.neurorobot.training.model.TrainingJob;
import ua.nure.neurorobot.training.repository.QueuedJobRef;
import ua.nure.neurorobot.training.repository.TrainingEpisodeSummaryRepository;
import ua.nure.neurorobot.training.repository.TrainingJobRepository;

/**
 * Database side of the worker pool: claims queued jobs, stores checkpoints, settles stopped jobs and recovers after a
 * restart. Lock order everywhere: session (FOR SHARE), then {@code participant_state} (through the state service),
 * then the job row; the checkpoint write takes the job row alone.
 */
@Service
public class JobStore {

    private static final Logger LOG = LoggerFactory.getLogger(JobStore.class);

    /** Jobs that wait for a worker: queued, or paused and put back to the queue when the pause ends. */
    private static final List<TrainingJobStatus> WAITING = List.of(TrainingJobStatus.QUEUED, TrainingJobStatus.PAUSED);

    private final TrainingJobRepository jobs;
    private final TrainingEpisodeSummaryRepository episodes;
    private final ParticipantDirectory directory;
    private final SessionQuery sessions;
    private final SessionClock sessionClock;
    private final RealtimePublisher publisher;
    private final ObjectProvider<JobQueueSignal> signal;
    private final TransactionTemplate claimTransaction;
    private final EntityManager entityManager;
    private final JsonMapper mapper;
    private final Clock clock;

    /**
     * Wires the store.
     *
     * @param jobs               job rows
     * @param episodes           episode rows
     * @param directory          participants of a session
     * @param sessions           session locks and state
     * @param sessionClock       pause arithmetic
     * @param publisher          realtime events
     * @param signal             wakes the pool (looked up lazily: the pool depends on this store)
     * @param transactionManager used for the claim of each candidate
     * @param entityManager      refreshes a locked row
     * @param mapper             reads and writes the job config
     * @param clock              application clock
     */
    public JobStore(TrainingJobRepository jobs, TrainingEpisodeSummaryRepository episodes, ParticipantDirectory directory,
                    SessionQuery sessions, SessionClock sessionClock, RealtimePublisher publisher,
                    ObjectProvider<JobQueueSignal> signal, PlatformTransactionManager transactionManager,
                    EntityManager entityManager, JsonMapper mapper, Clock clock) {
        this.jobs = jobs;
        this.episodes = episodes;
        this.directory = directory;
        this.sessions = sessions;
        this.sessionClock = sessionClock;
        this.publisher = publisher;
        this.signal = signal;
        this.claimTransaction = new TransactionTemplate(transactionManager);
        this.entityManager = entityManager;
        this.mapper = mapper;
        this.clock = clock;
    }

    /**
     * Takes the oldest claimable QUEUED job. Walks the whole queue in {@code (created_at, id)} order and skips a job
     * that cannot run now (paused session, row locked by another transaction); each candidate has its own transaction.
     *
     * @return the claimed job, empty when none can be claimed
     */
    public Optional<ClaimedJob> claimNext() {
        for (QueuedJobRef ref : jobs.findQueuedInOrder()) {
            try {
                Optional<ClaimedJob> claimed = claimTransaction.execute(status -> tryClaim(ref));
                if (claimed != null && claimed.isPresent()) {
                    return claimed;
                }
            } catch (RuntimeException e) {
                LOG.warn("Claim of training job {} failed: {}", ref.id(), e.getClass().getSimpleName());
            }
        }
        return Optional.empty();
    }

    private Optional<ClaimedJob> tryClaim(QueuedJobRef ref) {
        UUID sessionId = directory.sessionIdOf(ref.participantId());
        SessionState session = sessions.lockForPlayerCommand(sessionId);
        Optional<TrainingJob> locked = jobs.lockQueuedSkipLocked(ref.id());
        if (locked.isEmpty()) {
            return Optional.empty();
        }
        TrainingJob job = locked.get();
        boolean sessionOpen = session.status() == SessionStatus.ACTIVE;
        boolean stageOpen = job.getStageNo() == session.stage();
        if (sessionOpen && stageOpen && !sessionClock.canAdvance(session)) {
            return Optional.empty();
        }
        if (sessionOpen && stageOpen && !firstInLine(sessionId, job.getId())) {
            return Optional.empty();
        }
        boolean runnable = sessionOpen && stageOpen;
        job.setStatus(TrainingJobStatus.RUNNING);
        if (runnable && job.getStartedAt() == null) {
            job.setStartedAt(clock.instant());
        }
        jobs.save(job);
        if (runnable) {
            publishStatus(sessionId, job, TrainingJobStatus.RUNNING);
        }
        return Optional.of(new ClaimedJob(job.getId(), job.getParticipantId(), sessionId, runnable));
    }

    /**
     * Stores a checkpoint of a RUNNING job with the episode rows that belong to it and the time used so far.
     * Episode rows are written only here, so rows, {@code completed_episodes} and the checkpoint always agree.
     *
     * @param jobId      the job
     * @param checkpoint state to resume from
     * @param pending    finished episodes not stored yet, in order
     * @param spentMs    milliseconds of {@code train} time used by the job so far, all runs together
     * @return false when the job is gone or no longer RUNNING: the worker must stop
     */
    @Transactional
    public boolean writeCheckpoint(UUID jobId, TrainingCheckpoint checkpoint, List<TrainingEpisodeDto> pending, long spentMs) {
        Optional<TrainingJob> locked = lockFresh(jobId);
        if (locked.isEmpty() || locked.get().getStatus() != TrainingJobStatus.RUNNING) {
            return false;
        }
        TrainingJob job = locked.get();
        int stored = job.getCompletedEpisodes();
        int upTo = checkpoint.completedEpisodes();
        if (upTo < stored) {
            return true;
        }
        for (TrainingEpisodeDto episode : pending) {
            if (episode.episodeNo() > stored && episode.episodeNo() <= upTo) {
                episodes.save(TrainingJobMapper.row(jobId, episode, clock.instant()));
            }
        }
        JobConfig config = JobConfigs.fromJson(job.getConfig(), mapper);
        job.setConfig(JobConfigs.toJson(JobConfigs.withSpentMs(config, spentMs), mapper));
        job.setCheckpoint(checkpoint);
        job.setCompletedEpisodes(upTo);
        jobs.save(job);
        return true;
    }

    /**
     * Puts a stopped job back to QUEUED (shutdown, or pause that is over) or PAUSED, deciding again with the fresh
     * session state. A job that ends now is left untouched for {@link JobFinaliser}.
     *
     * @param jobId the job
     * @param stop  PAUSE or SHUTDOWN
     * @return what happened
     */
    @Transactional
    public SettleResult settleNonFinal(UUID jobId, StopReason stop) {
        Optional<TrainingJob> probe = jobs.findById(jobId);
        if (probe.isEmpty()) {
            return SettleResult.GONE;
        }
        UUID participantId = probe.get().getParticipantId();
        entityManager.detach(probe.get());
        UUID sessionId = directory.sessionIdOf(participantId);
        SessionState session = sessions.lockForPlayerCommand(sessionId);
        Optional<TrainingJob> locked = lockFresh(jobId);
        if (locked.isEmpty() || locked.get().getStatus() != TrainingJobStatus.RUNNING) {
            return SettleResult.GONE;
        }
        TrainingJob job = locked.get();
        JobOutcome outcome = JobSettlement.decide(new SettlementFacts(session.status(), session.stage(),
                sessionClock.canAdvance(session), job.getStageNo(), job.getRequestedEpisodes(), job.getCompletedEpisodes(),
                stop, TrainError.NONE));
        if (outcome.isFinal()) {
            return SettleResult.NEEDS_FINAL;
        }
        job.setStatus(outcome.status());
        jobs.save(job);
        publishStatus(sessionId, job, outcome.status());
        if (outcome.status() == TrainingJobStatus.QUEUED) {
            wake();
        }
        return SettleResult.WRITTEN;
    }

    /**
     * Moves the PAUSED jobs of a session back to QUEUED after the pause ended; their {@code created_at} is kept, so
     * they return to their original place in the queue. Runs in its own transaction (called after commit).
     *
     * @param sessionId the session
     * @return jobs requeued
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int requeuePaused(UUID sessionId) {
        SessionState session = sessions.lockForPlayerCommand(sessionId);
        if (!sessionClock.canAdvance(session)) {
            return 0;
        }
        List<UUID> participantIds = directory.idsBySession(sessionId);
        if (participantIds.isEmpty()) {
            return 0;
        }
        List<UUID> jobIds = jobs.findByParticipantIdInAndStatusInOrderByCreatedAtAscIdAsc(
                participantIds, List.of(TrainingJobStatus.PAUSED)).stream().map(TrainingJob::getId).toList();
        int count = 0;
        for (UUID jobId : jobIds) {
            Optional<TrainingJob> locked = lockFresh(jobId);
            if (locked.isPresent() && locked.get().getStatus() == TrainingJobStatus.PAUSED) {
                TrainingJob job = locked.get();
                job.setStatus(TrainingJobStatus.QUEUED);
                jobs.save(job);
                publishStatus(sessionId, job, TrainingJobStatus.QUEUED);
                count++;
            }
        }
        if (count > 0) {
            wake();
        }
        return count;
    }

    /**
     * Start-up recovery, before the dispatcher runs: RUNNING jobs become QUEUED, PAUSED jobs of a session that can
     * advance become QUEUED, and episode rows beyond the stored checkpoint are deleted.
     *
     * @return jobs put back to QUEUED
     */
    @Transactional
    public int recoverAtStartup() {
        List<TrainingJob> candidates = new ArrayList<>(jobs.findByStatusOrderByCreatedAtAscIdAsc(TrainingJobStatus.RUNNING));
        candidates.addAll(jobs.findByStatusOrderByCreatedAtAscIdAsc(TrainingJobStatus.PAUSED));
        List<UUID[]> refs = candidates.stream().map(j -> new UUID[] {j.getId(), j.getParticipantId()}).toList();
        int requeued = 0;
        for (UUID[] ref : refs) {
            // the delete clears the persistence context, so it runs before the row is loaded for change
            Optional<TrainingJob> probe = jobs.findById(ref[0]);
            if (probe.isEmpty()) {
                continue;
            }
            episodes.deleteAfter(ref[0], probe.get().getCompletedEpisodes());
            Optional<TrainingJob> locked = lockFresh(ref[0]);
            if (locked.isEmpty()) {
                continue;
            }
            TrainingJob job = locked.get();
            boolean requeue = job.getStatus() == TrainingJobStatus.RUNNING
                    || (job.getStatus() == TrainingJobStatus.PAUSED
                            && sessionClock.canAdvance(sessions.state(directory.sessionIdOf(ref[1]))));
            if (requeue) {
                job.setStatus(TrainingJobStatus.QUEUED);
                jobs.saveAndFlush(job);
                requeued++;
            }
        }
        return requeued;
    }

    /**
     * Whether no older job of the session waits before this one. A PAUSED job counts: after a resume it returns to
     * QUEUED only in {@link #requeuePaused}, after the resume committed (architecture c.6), and a younger QUEUED job
     * must not overtake it in that gap. Called under the session lock, so a resume that is not committed yet is not seen.
     */
    private boolean firstInLine(UUID sessionId, UUID jobId) {
        List<UUID> participantIds = directory.idsBySession(sessionId);
        if (participantIds.isEmpty()) {
            return true;
        }
        List<UUID> waiting = jobs.findIdsInClaimOrder(participantIds, WAITING);
        return waiting.isEmpty() || waiting.get(0).equals(jobId);
    }

    private Optional<TrainingJob> lockFresh(UUID jobId) {
        Optional<TrainingJob> locked = jobs.lockById(jobId);
        locked.ifPresent(entityManager::refresh);
        return locked;
    }

    private void publishStatus(UUID sessionId, TrainingJob job, TrainingJobStatus status) {
        JobConfig config = JobConfigs.fromJson(job.getConfig(), mapper);
        List<TrainingEpisodeDto> stored = TrainingJobMapper.episodes(episodes.findByIdJobIdOrderByIdEpisodeNoAsc(job.getId()));
        ProgressThrottle view = new ProgressThrottle(job.getParticipantId(), job.getId(), job.getRequestedEpisodes(), 1, 0L,
                () -> 0L, stored, ProgressThrottle.epsilonAfter(config.training(), job.getCompletedEpisodes()));
        TrainingProgressData data = view.status(status);
        publisher.publishAfterCommit(ProgressThrottle.message(sessionId, data));
    }

    private void wake() {
        JobQueueSignal pool = signal.getIfAvailable();
        if (pool != null) {
            pool.jobQueued();
        }
    }
}
