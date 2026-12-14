package ua.nure.neurorobot.training.service;

import java.util.List;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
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

/**
 * Reacts to the session events of architecture c.6: closes or stops the jobs of a stage that ends or a session that
 * is over (inside the command's transaction, order 20) and pauses or resumes them (after commit).
 */
@Component
public class TrainingSessionListener {

    private static final List<TrainingJobStatus> UNFINISHED =
            List.of(TrainingJobStatus.QUEUED, TrainingJobStatus.RUNNING, TrainingJobStatus.PAUSED);

    private final ParticipantDirectory directory;
    private final TrainingJobRepository jobs;
    private final JobFinaliser finaliser;
    private final JobStore store;
    private final StopFlags flags;

    /**
     * Wires the listener.
     *
     * @param directory participants of a session
     * @param jobs      job rows
     * @param finaliser ends a job
     * @param store     requeues paused jobs
     * @param flags     stop requests
     */
    public TrainingSessionListener(ParticipantDirectory directory, TrainingJobRepository jobs, JobFinaliser finaliser,
                                   JobStore store, StopFlags flags) {
        this.directory = directory;
        this.jobs = jobs;
        this.finaliser = finaliser;
        this.store = store;
        this.flags = flags;
    }

    /**
     * A stage was closed: queued and paused jobs end now, running ones are told to stop.
     *
     * @param event the unlock
     */
    @EventListener
    @Order(20)
    public void onStageUnlocked(StageUnlocked event) {
        for (TrainingJob job : unfinished(event.sessionId())) {
            if (job.getStatus() == TrainingJobStatus.RUNNING) {
                stopAfterCommit(job.getId(), StopReason.STAGE_CLOSED);
            } else {
                finaliser.finalise(job.getParticipantId(), job.getId(), StopReason.NONE, TrainError.NONE);
            }
        }
    }

    /**
     * The session ended normally: every unfinished job is cancelled.
     *
     * @param event the finish
     */
    @EventListener
    @Order(20)
    public void onFinished(SessionFinished event) {
        endAll(event.sessionId());
    }

    /**
     * The session was cancelled or expired: every unfinished job is cancelled.
     *
     * @param event the cancel
     */
    @EventListener
    @Order(20)
    public void onCancelled(SessionCancelled event) {
        endAll(event.sessionId());
    }

    /**
     * The global pause began: running jobs stop after their current episode.
     *
     * @param event the pause
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onPaused(SessionPaused event) {
        for (TrainingJob job : unfinished(event.sessionId())) {
            if (job.getStatus() == TrainingJobStatus.RUNNING) {
                flags.request(job.getId(), StopReason.PAUSE);
            }
        }
    }

    /**
     * The global pause ended: pause requests are withdrawn and paused jobs return to the queue.
     *
     * @param event the resume
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onResumed(SessionResumed event) {
        for (TrainingJob job : unfinished(event.sessionId())) {
            flags.clear(job.getId(), StopReason.PAUSE);
        }
        store.requeuePaused(event.sessionId());
    }

    private void endAll(UUID sessionId) {
        for (TrainingJob job : unfinished(sessionId)) {
            if (job.getStatus() == TrainingJobStatus.RUNNING) {
                stopAfterCommit(job.getId(), StopReason.SESSION_ENDED);
            }
            finaliser.finalise(job.getParticipantId(), job.getId(), StopReason.NONE, TrainError.NONE);
        }
    }

    private List<TrainingJob> unfinished(UUID sessionId) {
        List<UUID> participantIds = directory.idsBySession(sessionId);
        if (participantIds.isEmpty()) {
            return List.of();
        }
        return jobs.findByParticipantIdInAndStatusInOrderByCreatedAtAscIdAsc(participantIds, UNFINISHED);
    }

    private void stopAfterCommit(UUID jobId, StopReason reason) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    flags.request(jobId, reason);
                }
            });
        } else {
            flags.request(jobId, reason);
        }
    }
}
