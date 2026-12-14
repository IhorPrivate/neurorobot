package ua.nure.neurorobot.training.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import ua.nure.neurorobot.events.api.SessionCancelled;
import ua.nure.neurorobot.events.api.SessionFinished;
import ua.nure.neurorobot.events.api.SessionPaused;
import ua.nure.neurorobot.events.api.SessionResumed;
import ua.nure.neurorobot.events.api.StageUnlocked;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.training.dto.TrainingJobStatus;
import ua.nure.neurorobot.training.model.TrainingJob;
import ua.nure.neurorobot.training.repository.TrainingJobRepository;

/** Rows U31 and U32: how the jobs react to the session events of architecture c.6. */
class TrainingSessionListenerTest {

    private static final Instant NOW = Instant.parse("2026-12-14T10:00:00Z");

    private final ParticipantDirectory directory = mock(ParticipantDirectory.class);
    private final TrainingJobRepository jobs = mock(TrainingJobRepository.class);
    private final JobFinaliser finaliser = mock(JobFinaliser.class);
    private final JobStore store = mock(JobStore.class);
    private final StopFlags flags = new StopFlags();
    private final UUID sessionId = UUID.randomUUID();
    private final UUID adminId = UUID.randomUUID();

    private TrainingSessionListener listener;
    private TrainingJob queued;
    private TrainingJob running;
    private TrainingJob paused;

    private TrainingJob job(TrainingJobStatus status) {
        TrainingJob job = new TrainingJob();
        ReflectionTestUtils.setField(job, "id", UUID.randomUUID());
        job.setParticipantId(UUID.randomUUID());
        job.setStatus(status);
        return job;
    }

    @BeforeEach
    void setUp() {
        listener = new TrainingSessionListener(directory, jobs, finaliser, store, flags);
        queued = job(TrainingJobStatus.QUEUED);
        running = job(TrainingJobStatus.RUNNING);
        paused = job(TrainingJobStatus.PAUSED);
        when(directory.idsBySession(sessionId)).thenReturn(List.of(queued.getParticipantId(), running.getParticipantId(),
                paused.getParticipantId()));
        when(jobs.findByParticipantIdInAndStatusInOrderByCreatedAtAscIdAsc(anyCollection(), anyCollection()))
                .thenReturn(List.of(queued, running, paused));
    }

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private static void commit(List<TransactionSynchronization> synchronizations) {
        synchronizations.forEach(TransactionSynchronization::afterCommit);
    }

    @Test
    @DisplayName("U31 StageUnlocked: a RUNNING job gets its flag after commit only; QUEUED and PAUSED jobs are finalised in the transaction")
    void U31_stageUnlocked() {
        // red when RUNNING jobs are finalised in the transaction as well
        TransactionSynchronizationManager.initSynchronization();

        listener.onStageUnlocked(new StageUnlocked(sessionId, adminId, 5L, 1, 2, NOW));

        verify(finaliser).finalise(queued.getParticipantId(), queued.getId(), StopReason.NONE, TrainError.NONE);
        verify(finaliser).finalise(paused.getParticipantId(), paused.getId(), StopReason.NONE, TrainError.NONE);
        verify(finaliser, never()).finalise(running.getParticipantId(), running.getId(), StopReason.NONE, TrainError.NONE);
        assertThat(flags.peek(running.getId())).isEqualTo(StopReason.NONE);

        commit(List.copyOf(TransactionSynchronizationManager.getSynchronizations()));

        assertThat(flags.peek(running.getId())).isEqualTo(StopReason.STAGE_CLOSED);
        assertThat(flags.peek(queued.getId())).isEqualTo(StopReason.NONE);
    }

    @Test
    @DisplayName("U31 without a transaction the stage-closed flag is raised at once")
    void U31_stageUnlocked_noTransaction() {
        // red when the flag is registered but never raised outside a transaction
        listener.onStageUnlocked(new StageUnlocked(sessionId, adminId, 5L, 1, 2, NOW));

        assertThat(flags.peek(running.getId())).isEqualTo(StopReason.STAGE_CLOSED);
    }

    @Test
    @DisplayName("U32 SessionPaused flags RUNNING jobs only; SessionResumed clears PAUSE and requeues; Finished and Cancelled finalise every unfinished job")
    void U32_pauseResumeAndEnd() {
        // red when QUEUED jobs are flagged too
        listener.onPaused(new SessionPaused(sessionId, adminId, 6L, NOW));

        assertThat(flags.peek(running.getId())).isEqualTo(StopReason.PAUSE);
        assertThat(flags.peek(queued.getId())).isEqualTo(StopReason.NONE);
        assertThat(flags.peek(paused.getId())).isEqualTo(StopReason.NONE);

        flags.request(queued.getId(), StopReason.STAGE_CLOSED);
        listener.onResumed(new SessionResumed(sessionId, adminId, 7L, 1000L, NOW));

        assertThat(flags.peek(running.getId())).isEqualTo(StopReason.NONE);
        assertThat(flags.peek(queued.getId())).isEqualTo(StopReason.STAGE_CLOSED);
        verify(store).requeuePaused(sessionId);

        TransactionSynchronizationManager.initSynchronization();
        listener.onFinished(new SessionFinished(sessionId, adminId, 8L, 2, NOW));
        for (TrainingJob job : List.of(queued, running, paused)) {
            verify(finaliser).finalise(job.getParticipantId(), job.getId(), StopReason.NONE, TrainError.NONE);
        }
        assertThat(flags.peek(running.getId())).isEqualTo(StopReason.NONE);
        commit(List.copyOf(TransactionSynchronizationManager.getSynchronizations()));
        assertThat(flags.peek(running.getId())).isEqualTo(StopReason.SESSION_ENDED);
        TransactionSynchronizationManager.clearSynchronization();

        listener.onCancelled(new SessionCancelled(sessionId, adminId, 9L, 2, NOW));
        verify(finaliser, org.mockito.Mockito.times(2))
                .finalise(paused.getParticipantId(), paused.getId(), StopReason.NONE, TrainError.NONE);
    }

    @Test
    @DisplayName("U32 a session without participants has nothing to do")
    void U32_emptySession() {
        // red when the empty id list is passed to the repository query
        UUID empty = UUID.randomUUID();
        when(directory.idsBySession(empty)).thenReturn(List.of());

        listener.onPaused(new SessionPaused(empty, adminId, 6L, NOW));
        listener.onFinished(new SessionFinished(empty, adminId, 8L, 2, NOW));

        verify(finaliser, never()).finalise(any(), any(), any(), any());
        verify(jobs, never()).findByParticipantIdInAndStatusInOrderByCreatedAtAscIdAsc(
                org.mockito.ArgumentMatchers.argThat(ids -> ids.isEmpty()), any());
    }
}
