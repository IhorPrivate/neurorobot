package ua.nure.neurorobot.attempts.service;

import java.util.List;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import ua.nure.neurorobot.attempts.dto.AttemptEndReason;
import ua.nure.neurorobot.attempts.dto.AttemptStatus;
import ua.nure.neurorobot.attempts.model.Attempt;
import ua.nure.neurorobot.attempts.repository.AttemptRepository;
import ua.nure.neurorobot.events.api.SessionCancelled;
import ua.nure.neurorobot.events.api.SessionFinished;
import ua.nure.neurorobot.events.api.StageUnlocked;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;

/**
 * Aborts the RUNNING attempts when the teacher closes the stage or ends the session. The listeners run in the
 * teacher's command transaction at order 10, before training (20), participants (30) and scores (60); the ticker finds
 * the attempt no longer RUNNING at its next tick and parks the run.
 */
@Component
public class AttemptAbortListener {

    private final ParticipantDirectory directory;
    private final AttemptRepository attempts;
    private final AttemptSettlement settlement;

    AttemptAbortListener(ParticipantDirectory directory, AttemptRepository attempts, AttemptSettlement settlement) {
        this.directory = directory;
        this.attempts = attempts;
        this.settlement = settlement;
    }

    /** The teacher unlocked the next stage: the attempts of the closed stage end with STAGE_CLOSED. */
    @EventListener
    @Order(10)
    public void onStageUnlocked(StageUnlocked event) {
        abort(event.sessionId(), event.closedStage(), AttemptEndReason.STAGE_CLOSED);
    }

    /** The session finished: every RUNNING attempt ends with SESSION_FINISHED. */
    @EventListener
    @Order(10)
    public void onFinished(SessionFinished event) {
        abort(event.sessionId(), null, AttemptEndReason.SESSION_FINISHED);
    }

    /** The session was cancelled: every RUNNING attempt ends with SESSION_FINISHED. */
    @EventListener
    @Order(10)
    public void onCancelled(SessionCancelled event) {
        abort(event.sessionId(), null, AttemptEndReason.SESSION_FINISHED);
    }

    private void abort(UUID sessionId, Integer stage, AttemptEndReason reason) {
        List<UUID> ids = directory.idsBySession(sessionId);
        if (ids.isEmpty()) {
            return;
        }
        for (Attempt attempt : attempts.findByParticipantIdInAndStatus(ids, AttemptStatus.RUNNING)) {
            if (stage == null || attempt.getStageNo() == stage) {
                settlement.abort(attempt.getParticipantId(), attempt.getId(), sessionId, reason);
            }
        }
    }
}
