package ua.nure.neurorobot.training.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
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
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.ai.ModelArchitecture;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.ai.TrainingCheckpoint;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.service.SessionClock;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionState;
import ua.nure.neurorobot.training.dto.TrainingEpisodeDto;
import ua.nure.neurorobot.training.dto.TrainingJobStatus;
import ua.nure.neurorobot.training.model.TrainingEpisodeSummary;
import ua.nure.neurorobot.training.model.TrainingJob;
import ua.nure.neurorobot.training.repository.QueuedJobRef;
import ua.nure.neurorobot.training.repository.TrainingEpisodeSummaryRepository;
import ua.nure.neurorobot.training.repository.TrainingJobRepository;
import ua.nure.neurorobot.worlds.robotics.RoboticsWorld;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;

/** Rows U36 to U40, U46 and U47: the database side of the pool, every branch with mocked repositories. */
@SuppressWarnings("unchecked")
class JobStoreTest {

    private static final Instant NOW = Instant.parse("2026-12-14T10:00:00Z");

    private final RoboticsWorld world = new RoboticsWorld();
    private final JsonMapper mapper = JsonMapper.builder().build();
    private final TrainingJobRepository jobs = mock(TrainingJobRepository.class);
    private final TrainingEpisodeSummaryRepository episodes = mock(TrainingEpisodeSummaryRepository.class);
    private final ParticipantDirectory directory = mock(ParticipantDirectory.class);
    private final SessionQuery sessions = mock(SessionQuery.class);
    private final SessionClock sessionClock = mock(SessionClock.class);
    private final RealtimePublisher publisher = mock(RealtimePublisher.class);
    private final ObjectProvider<JobQueueSignal> signal = mock(ObjectProvider.class);
    private final JobQueueSignal pool = mock(JobQueueSignal.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final EntityManager entityManager = mock(EntityManager.class);

    private final UUID sessionId = UUID.randomUUID();
    private final UUID participantId = UUID.randomUUID();
    private final SessionState active = new SessionState(SessionStatus.ACTIVE, 1, false, 3L);

    private JobStore store;

    @BeforeEach
    void setUp() {
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(signal.getIfAvailable()).thenReturn(pool);
        when(directory.sessionIdOf(participantId)).thenReturn(sessionId);
        when(sessions.lockForPlayerCommand(sessionId)).thenReturn(active);
        when(sessionClock.canAdvance(any())).thenReturn(true);
        when(jobs.save(any(TrainingJob.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jobs.saveAndFlush(any(TrainingJob.class))).thenAnswer(inv -> inv.getArgument(0));
        when(episodes.findByIdJobIdOrderByIdEpisodeNoAsc(any())).thenReturn(List.of());
        store = new JobStore(jobs, episodes, directory, sessions, sessionClock, publisher, signal, transactions, entityManager, mapper,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private TrainingJob job(UUID id, UUID owner, TrainingJobStatus status, int stage, int completed) {
        TrainingJob job = new TrainingJob();
        ReflectionTestUtils.setField(job, "id", id);
        job.setParticipantId(owner);
        job.setStageNo(stage);
        job.setInputModelId(UUID.randomUUID());
        job.setPackKey("train.demo");
        job.setStrategy(TrainingStrategy.EXPLORER);
        job.setStatus(status);
        job.setRequestedEpisodes(30);
        job.setCompletedEpisodes(completed);
        job.setSeed(5L);
        job.setConfig(JobConfigs.toJson(JobConfigs.build(world.manifest(), world.manifest().levels().get(0),
                JobConfigs.strategy(world.manifest(), TrainingStrategy.EXPLORER), 30), mapper));
        return job;
    }

    private TrainingJob queued(UUID id) {
        TrainingJob job = job(id, participantId, TrainingJobStatus.QUEUED, 1, 0);
        when(jobs.findQueuedInOrder()).thenReturn(List.of(new QueuedJobRef(id, participantId)));
        when(jobs.lockQueuedSkipLocked(id)).thenReturn(Optional.of(job));
        return job;
    }

    private TrainingJob running(UUID id, int completed) {
        TrainingJob job = job(id, participantId, TrainingJobStatus.RUNNING, 1, completed);
        when(jobs.findById(id)).thenReturn(Optional.of(job));
        when(jobs.lockById(id)).thenReturn(Optional.of(job));
        return job;
    }

    @Test
    @DisplayName("U36 claimNext: nothing queued, a failing candidate is skipped, a locked row is skipped")
    void U36_queueWalk() {
        // red when one failing candidate ends the walk: the jobs behind it starve
        when(jobs.findQueuedInOrder()).thenReturn(List.of());
        assertThat(store.claimNext()).isEmpty();

        UUID brokenOwner = UUID.randomUUID();
        UUID lockedOwner = UUID.randomUUID();
        UUID brokenId = UUID.randomUUID();
        UUID lockedId = UUID.randomUUID();
        UUID goodId = UUID.randomUUID();
        when(directory.sessionIdOf(brokenOwner)).thenThrow(new IllegalStateException("participant vanished"));
        when(directory.sessionIdOf(lockedOwner)).thenReturn(sessionId);
        when(jobs.lockQueuedSkipLocked(lockedId)).thenReturn(Optional.empty());
        TrainingJob good = job(goodId, participantId, TrainingJobStatus.QUEUED, 1, 0);
        when(jobs.lockQueuedSkipLocked(goodId)).thenReturn(Optional.of(good));
        when(jobs.findQueuedInOrder()).thenReturn(List.of(new QueuedJobRef(brokenId, brokenOwner),
                new QueuedJobRef(lockedId, lockedOwner), new QueuedJobRef(goodId, participantId)));

        Optional<ClaimedJob> claimed = store.claimNext();

        assertThat(claimed).isPresent();
        assertThat(claimed.get().jobId()).isEqualTo(goodId);
        assertThat(claimed.get().runnable()).isTrue();
        assertThat(claimed.get().sessionId()).isEqualTo(sessionId);
        assertThat(good.getStatus()).isEqualTo(TrainingJobStatus.RUNNING);
        assertThat(good.getStartedAt()).isEqualTo(NOW);
        verify(publisher).publishAfterCommit(any(RealtimeMessage.class));

        // every candidate fails or is locked: nothing is claimed
        when(jobs.findQueuedInOrder()).thenReturn(List.of(new QueuedJobRef(brokenId, brokenOwner), new QueuedJobRef(lockedId, lockedOwner)));
        assertThat(store.claimNext()).isEmpty();
    }

    @Test
    @DisplayName("U36 a session that cannot advance leaves the job QUEUED; a closed stage or a session that is not active claims it not runnable and silent")
    void U36_runnableRules() {
        // red when a job of a paused session is claimed as runnable
        UUID id = UUID.randomUUID();
        TrainingJob job = queued(id);
        when(sessionClock.canAdvance(active)).thenReturn(false);

        assertThat(store.claimNext()).isEmpty();

        assertThat(job.getStatus()).isEqualTo(TrainingJobStatus.QUEUED);
        verify(jobs, never()).save(any());
        verify(publisher, never()).publishAfterCommit(any());

        // stage 1 closed, the session is on stage 2
        when(sessions.lockForPlayerCommand(sessionId)).thenReturn(new SessionState(SessionStatus.ACTIVE, 2, false, 4L));
        Optional<ClaimedJob> closedStage = store.claimNext();
        assertThat(closedStage).isPresent();
        assertThat(closedStage.get().runnable()).isFalse();
        assertThat(job.getStatus()).isEqualTo(TrainingJobStatus.RUNNING);
        assertThat(job.getStartedAt()).isNull();

        // a finished session
        job.setStatus(TrainingJobStatus.QUEUED);
        when(sessions.lockForPlayerCommand(sessionId)).thenReturn(new SessionState(SessionStatus.FINISHED, 2, false, 5L));
        Optional<ClaimedJob> finished = store.claimNext();
        assertThat(finished).isPresent();
        assertThat(finished.get().runnable()).isFalse();
        assertThat(job.getStartedAt()).isNull();
        verify(publisher, never()).publishAfterCommit(any());
    }

    @Test
    @DisplayName("U36 a job that was started before keeps its startedAt when it is claimed again")
    void U36_startedAtIsKept() {
        // red when startedAt is overwritten on every claim
        UUID id = UUID.randomUUID();
        TrainingJob job = queued(id);
        Instant earlier = NOW.minusSeconds(600);
        job.setStartedAt(earlier);

        assertThat(store.claimNext()).isPresent();

        assertThat(job.getStartedAt()).isEqualTo(earlier);
    }

    @Test
    @DisplayName("U46 claimNext: an older PAUSED job of the session blocks a younger runnable claim; when the younger job heads the line it is claimed")
    void U46_olderWaitingJobBlocksTheClaim() {
        // red when tryClaim drops the firstInLine check, or WAITING holds QUEUED only: B is claimed while A is PAUSED
        UUID jobA = UUID.randomUUID();
        UUID jobB = UUID.randomUUID();
        UUID otherParticipant = UUID.randomUUID();
        TrainingJob b = queued(jobB);
        when(directory.idsBySession(sessionId)).thenReturn(List.of(participantId, otherParticipant));
        when(jobs.findIdsInClaimOrder(List.of(participantId, otherParticipant),
                List.of(TrainingJobStatus.QUEUED, TrainingJobStatus.PAUSED))).thenReturn(List.of(jobA, jobB));

        assertThat(store.claimNext()).isEmpty();

        assertThat(b.getStatus()).isEqualTo(TrainingJobStatus.QUEUED);
        verify(jobs, never()).save(any());
        verify(publisher, never()).publishAfterCommit(any());

        when(jobs.findIdsInClaimOrder(List.of(participantId, otherParticipant),
                List.of(TrainingJobStatus.QUEUED, TrainingJobStatus.PAUSED))).thenReturn(List.of(jobB));

        Optional<ClaimedJob> claimed = store.claimNext();

        assertThat(claimed).isPresent();
        assertThat(claimed.get().jobId()).isEqualTo(jobB);
        assertThat(claimed.get().runnable()).isTrue();
        assertThat(b.getStatus()).isEqualTo(TrainingJobStatus.RUNNING);
        verify(publisher).publishAfterCommit(any(RealtimeMessage.class));
    }

    @Test
    @DisplayName("U47 claimNext: a closed stage or a finished session claims the job not runnable even when an older job waits")
    void U47_lineCheckAppliesToRunnableClaimsOnly() {
        // red when firstInLine is applied before the sessionOpen && stageOpen condition: the finalising claim is refused and the job stays QUEUED
        UUID jobA = UUID.randomUUID();
        UUID jobB = UUID.randomUUID();
        TrainingJob b = queued(jobB);
        when(directory.idsBySession(sessionId)).thenReturn(List.of(participantId));
        when(jobs.findIdsInClaimOrder(List.of(participantId), List.of(TrainingJobStatus.QUEUED, TrainingJobStatus.PAUSED)))
                .thenReturn(List.of(jobA, jobB));

        // stage 1 closed, the session is on stage 2
        when(sessions.lockForPlayerCommand(sessionId)).thenReturn(new SessionState(SessionStatus.ACTIVE, 2, false, 4L));
        Optional<ClaimedJob> closedStage = store.claimNext();
        assertThat(closedStage).isPresent();
        assertThat(closedStage.get().jobId()).isEqualTo(jobB);
        assertThat(closedStage.get().runnable()).isFalse();
        assertThat(b.getStatus()).isEqualTo(TrainingJobStatus.RUNNING);

        // a finished session
        b.setStatus(TrainingJobStatus.QUEUED);
        when(sessions.lockForPlayerCommand(sessionId)).thenReturn(new SessionState(SessionStatus.FINISHED, 2, false, 5L));
        Optional<ClaimedJob> finished = store.claimNext();
        assertThat(finished).isPresent();
        assertThat(finished.get().runnable()).isFalse();
        verify(publisher, never()).publishAfterCommit(any());
    }

    private TrainingCheckpoint checkpoint(int completed) {
        return new TrainingCheckpoint(new ModelArchitecture(1, List.of("wall_ahead"), List.of("MOVE_FORWARD"), List.of()),
                new ModelParameters(1, List.of(), List.of()), Map.of(), completed, "");
    }

    @Test
    @DisplayName("U37 writeCheckpoint: gone or not RUNNING -> false; an older checkpoint writes nothing; only rows in (stored, upTo] are saved with the spent time")
    void U37_writeCheckpoint() {
        // red when every pending row is saved: rows beyond the checkpoint would exist after a crash
        UUID id = UUID.randomUUID();
        when(jobs.lockById(id)).thenReturn(Optional.empty());
        assertThat(store.writeCheckpoint(id, checkpoint(5), List.of(), 10L)).isFalse();

        TrainingJob queued = job(id, participantId, TrainingJobStatus.QUEUED, 1, 0);
        when(jobs.lockById(id)).thenReturn(Optional.of(queued));
        assertThat(store.writeCheckpoint(id, checkpoint(5), List.of(), 10L)).isFalse();

        TrainingJob job = running(id, 10);
        assertThat(store.writeCheckpoint(id, checkpoint(5), List.of(new TrainingEpisodeDto(5, 1.0, 3, true)), 10L)).isTrue();
        verify(episodes, never()).save(any());
        verify(jobs, never()).save(any());

        List<TrainingEpisodeDto> pending = new java.util.ArrayList<>();
        for (int no = 8; no <= 24; no++) {
            pending.add(new TrainingEpisodeDto(no, no * 0.5, 10, no % 2 == 0));
        }
        assertThat(store.writeCheckpoint(id, checkpoint(20), pending, 1234L)).isTrue();

        verify(episodes, times(10)).save(any(TrainingEpisodeSummary.class));
        assertThat(job.getCompletedEpisodes()).isEqualTo(20);
        assertThat(job.getCheckpoint().completedEpisodes()).isEqualTo(20);
        assertThat(JobConfigs.fromJson(job.getConfig(), mapper).spentMs()).isEqualTo(1234L);
        verify(jobs).save(job);
    }

    @Test
    @DisplayName("U38 settleNonFinal: missing or not RUNNING -> GONE; the session ended -> NEEDS_FINAL untouched")
    void U38_goneAndNeedsFinal() {
        // red when a job that is no longer RUNNING is written back
        UUID id = UUID.randomUUID();
        when(jobs.findById(id)).thenReturn(Optional.empty());
        assertThat(store.settleNonFinal(id, StopReason.PAUSE)).isEqualTo(SettleResult.GONE);

        TrainingJob job = job(id, participantId, TrainingJobStatus.RUNNING, 1, 10);
        when(jobs.findById(id)).thenReturn(Optional.of(job));
        when(jobs.lockById(id)).thenReturn(Optional.empty());
        assertThat(store.settleNonFinal(id, StopReason.PAUSE)).isEqualTo(SettleResult.GONE);

        TrainingJob cancelled = job(id, participantId, TrainingJobStatus.CANCELLED, 1, 10);
        when(jobs.lockById(id)).thenReturn(Optional.of(cancelled));
        assertThat(store.settleNonFinal(id, StopReason.PAUSE)).isEqualTo(SettleResult.GONE);

        when(jobs.lockById(id)).thenReturn(Optional.of(job));
        when(sessions.lockForPlayerCommand(sessionId)).thenReturn(new SessionState(SessionStatus.FINISHED, 1, false, 5L));
        assertThat(store.settleNonFinal(id, StopReason.SHUTDOWN)).isEqualTo(SettleResult.NEEDS_FINAL);

        assertThat(job.getStatus()).isEqualTo(TrainingJobStatus.RUNNING);
        verify(jobs, never()).save(any());
        verify(publisher, never()).publishAfterCommit(any());
    }

    @Test
    @DisplayName("U38 a PAUSE that cannot advance parks the job as PAUSED without a wake; SHUTDOWN requeues and wakes, also without a pool bean")
    void U38_pausedAndRequeued() {
        // red when PAUSED wakes the pool or SHUTDOWN does not
        UUID id = UUID.randomUUID();
        TrainingJob job = running(id, 10);
        when(sessionClock.canAdvance(active)).thenReturn(false);

        assertThat(store.settleNonFinal(id, StopReason.PAUSE)).isEqualTo(SettleResult.WRITTEN);

        assertThat(job.getStatus()).isEqualTo(TrainingJobStatus.PAUSED);
        verify(pool, never()).jobQueued();
        verify(publisher).publishAfterCommit(any(RealtimeMessage.class));

        job.setStatus(TrainingJobStatus.RUNNING);
        assertThat(store.settleNonFinal(id, StopReason.SHUTDOWN)).isEqualTo(SettleResult.WRITTEN);

        assertThat(job.getStatus()).isEqualTo(TrainingJobStatus.QUEUED);
        verify(pool).jobQueued();

        job.setStatus(TrainingJobStatus.RUNNING);
        when(signal.getIfAvailable()).thenReturn(null);
        assertThat(store.settleNonFinal(id, StopReason.SHUTDOWN)).isEqualTo(SettleResult.WRITTEN);
        assertThat(job.getStatus()).isEqualTo(TrainingJobStatus.QUEUED);
        verify(pool, times(1)).jobQueued();
    }

    @Test
    @DisplayName("U39 requeuePaused: a session that cannot advance or without participants -> 0; a job that is no longer PAUSED is skipped; the wake only follows a requeue")
    void U39_requeuePaused() {
        // red when the wake follows an empty requeue or a job that moved on is requeued
        when(sessionClock.canAdvance(active)).thenReturn(false);
        assertThat(store.requeuePaused(sessionId)).isZero();
        verify(directory, never()).idsBySession(any());

        when(sessionClock.canAdvance(active)).thenReturn(true);
        when(directory.idsBySession(sessionId)).thenReturn(List.of());
        assertThat(store.requeuePaused(sessionId)).isZero();

        UUID parked = UUID.randomUUID();
        UUID moved = UUID.randomUUID();
        TrainingJob parkedJob = job(parked, participantId, TrainingJobStatus.PAUSED, 1, 10);
        TrainingJob movedJob = job(moved, participantId, TrainingJobStatus.PAUSED, 1, 10);
        TrainingJob movedLocked = job(moved, participantId, TrainingJobStatus.CANCELLED, 1, 10);
        when(directory.idsBySession(sessionId)).thenReturn(List.of(participantId));
        when(jobs.findByParticipantIdInAndStatusInOrderByCreatedAtAscIdAsc(any(), any())).thenReturn(List.of(parkedJob, movedJob));
        when(jobs.lockById(parked)).thenReturn(Optional.of(parkedJob));
        when(jobs.lockById(moved)).thenReturn(Optional.of(movedLocked));

        assertThat(store.requeuePaused(sessionId)).isEqualTo(1);

        assertThat(parkedJob.getStatus()).isEqualTo(TrainingJobStatus.QUEUED);
        assertThat(movedLocked.getStatus()).isEqualTo(TrainingJobStatus.CANCELLED);
        verify(pool, times(1)).jobQueued();

        // nothing left to requeue: no wake
        when(jobs.lockById(parked)).thenReturn(Optional.empty());
        assertThat(store.requeuePaused(sessionId)).isZero();
        verify(pool, times(1)).jobQueued();
    }

    @Test
    @DisplayName("U40 recoverAtStartup: RUNNING -> QUEUED, PAUSED of a session that can advance -> QUEUED, PAUSED of a paused session stays, rows beyond the checkpoint go, vanished rows are skipped")
    void U40_recoverAtStartup() {
        // red when every PAUSED job is requeued: a paused session would start training at boot
        UUID advancing = UUID.randomUUID();
        UUID frozen = UUID.randomUUID();
        UUID sessionA = UUID.randomUUID();
        UUID sessionB = UUID.randomUUID();
        UUID ownerA = UUID.randomUUID();
        UUID ownerB = UUID.randomUUID();
        SessionState stateA = new SessionState(SessionStatus.ACTIVE, 1, false, 7L);
        SessionState stateB = new SessionState(SessionStatus.ACTIVE, 1, true, 8L);
        when(directory.sessionIdOf(ownerA)).thenReturn(sessionA);
        when(directory.sessionIdOf(ownerB)).thenReturn(sessionB);
        when(sessions.state(sessionA)).thenReturn(stateA);
        when(sessions.state(sessionB)).thenReturn(stateB);
        when(sessionClock.canAdvance(stateA)).thenReturn(true);
        when(sessionClock.canAdvance(stateB)).thenReturn(false);

        UUID runningId = UUID.randomUUID();
        UUID vanishedId = UUID.randomUUID();
        UUID unlockedId = UUID.randomUUID();
        TrainingJob runningJob = job(runningId, participantId, TrainingJobStatus.RUNNING, 1, 10);
        TrainingJob vanished = job(vanishedId, participantId, TrainingJobStatus.RUNNING, 1, 0);
        TrainingJob advancingJob = job(advancing, ownerA, TrainingJobStatus.PAUSED, 1, 5);
        TrainingJob frozenJob = job(frozen, ownerB, TrainingJobStatus.PAUSED, 1, 5);
        TrainingJob unlocked = job(unlockedId, participantId, TrainingJobStatus.PAUSED, 1, 5);
        when(jobs.findByStatusOrderByCreatedAtAscIdAsc(TrainingJobStatus.RUNNING)).thenReturn(List.of(runningJob, vanished));
        when(jobs.findByStatusOrderByCreatedAtAscIdAsc(TrainingJobStatus.PAUSED)).thenReturn(List.of(advancingJob, frozenJob, unlocked));
        for (TrainingJob job : List.of(runningJob, advancingJob, frozenJob, unlocked)) {
            when(jobs.findById(job.getId())).thenReturn(Optional.of(job));
            when(jobs.lockById(job.getId())).thenReturn(Optional.of(job));
        }
        when(jobs.findById(vanishedId)).thenReturn(Optional.empty());
        when(jobs.lockById(unlockedId)).thenReturn(Optional.empty());

        assertThat(store.recoverAtStartup()).isEqualTo(2);

        assertThat(runningJob.getStatus()).isEqualTo(TrainingJobStatus.QUEUED);
        assertThat(advancingJob.getStatus()).isEqualTo(TrainingJobStatus.QUEUED);
        assertThat(frozenJob.getStatus()).isEqualTo(TrainingJobStatus.PAUSED);
        verify(episodes).deleteAfter(runningId, 10);
        verify(episodes).deleteAfter(advancing, 5);
        verify(episodes).deleteAfter(frozen, 5);
        verify(episodes, never()).deleteAfter(eq(vanishedId), anyInt());
        verify(jobs, times(2)).saveAndFlush(any(TrainingJob.class));
        verify(pool, never()).jobQueued();
    }
}
