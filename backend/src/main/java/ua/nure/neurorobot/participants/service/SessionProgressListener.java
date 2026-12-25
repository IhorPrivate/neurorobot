package ua.nure.neurorobot.participants.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import ua.nure.neurorobot.events.api.SessionCancelled;
import ua.nure.neurorobot.events.api.SessionFinished;
import ua.nure.neurorobot.events.api.SessionStarted;
import ua.nure.neurorobot.events.api.StageUnlocked;
import ua.nure.neurorobot.participants.dto.ParticipantStatus;
import ua.nure.neurorobot.participants.model.Participant;
import ua.nure.neurorobot.participants.model.ParticipantState;
import ua.nure.neurorobot.participants.model.StageProgress;
import ua.nure.neurorobot.participants.model.StageProgressId;
import ua.nure.neurorobot.participants.repository.ParticipantRepository;
import ua.nure.neurorobot.participants.repository.ParticipantStateRepository;
import ua.nure.neurorobot.participants.repository.StageProgressRepository;
import ua.nure.neurorobot.sessions.dto.StageStatus;

/**
 * Moves the stage rows and statuses of every participant when the teacher starts, advances or ends the session
 * (architecture c.6, listener order 30). Runs inside the transaction of the session command; each participant is
 * changed through {@link ParticipantStateService#mutate}. Publishes no {@code participant.status}: clients refetch on
 * {@code session.*}.
 */
@Component
public class SessionProgressListener {

    private final ParticipantRepository participants;
    private final ParticipantStateRepository states;
    private final StageProgressRepository stageRows;
    private final ParticipantStateService stateService;
    private final StateHead head;
    private final Clock clock;

    SessionProgressListener(ParticipantRepository participants, ParticipantStateRepository states,
                            StageProgressRepository stageRows, ParticipantStateService stateService, StateHead head, Clock clock) {
        this.participants = participants;
        this.states = states;
        this.stageRows = stageRows;
        this.stateService = stateService;
        this.head = head;
        this.clock = clock;
    }

    /**
     * LOBBY became ACTIVE: the first stage opens for everyone.
     *
     * @param event the start
     */
    @EventListener
    @Order(30)
    public void onStarted(SessionStarted event) {
        Instant now = clock.instant();
        forEach(event.sessionId(), id -> open(id, 1, now));
    }

    /**
     * The teacher closed one stage and opened the next.
     *
     * @param event the unlock
     */
    @EventListener
    @Order(30)
    public void onStageUnlocked(StageUnlocked event) {
        Instant now = clock.instant();
        forEach(event.sessionId(), id -> {
            close(id, event.closedStage(), now);
            open(id, event.openedStage(), now);
        });
    }

    /**
     * The session ended normally.
     *
     * @param event the finish
     */
    @EventListener
    @Order(30)
    public void onFinished(SessionFinished event) {
        Instant now = clock.instant();
        forEach(event.sessionId(), id -> finish(id, event.closedStage(), now));
    }

    /**
     * The session was cancelled or expired.
     *
     * @param event the cancel
     */
    @EventListener
    @Order(30)
    public void onCancelled(SessionCancelled event) {
        Instant now = clock.instant();
        forEach(event.sessionId(), id -> finish(id, event.closedStage(), now));
    }

    private void forEach(UUID sessionId, Consumer<UUID> change) {
        List<Participant> all = participants.findBySessionIdOrderByJoinedAtAscIdAsc(sessionId);
        for (Participant participant : all) {
            UUID id = participant.getId();
            stateService.mutate(id, context -> {
                change.accept(id);
                return null;
            });
        }
    }

    /** Opens a stage and makes it the current one; the participant plays. */
    private void open(UUID participantId, int stageNo, Instant now) {
        if (stageNo < 1 || stageNo > 2) { // SABOTAGE S08
            return;
        }
        StageProgress row = row(participantId, stageNo);
        if (row != null && row.getStatus() == StageStatus.LOCKED) {
            row.setStatus(StageStatus.OPEN);
            row.setUnlockedAt(now);
            row.setVersion(row.getVersion() + 1);
        }
        ParticipantState state = states.findById(participantId).orElseThrow();
        state.setCurrentStage(stageNo);
        head.changeStatus(participantId, ParticipantStatus.PLAYING);
    }

    /** Closes a stage that was OPEN or WAITING. */
    private void close(UUID participantId, int stageNo, Instant now) {
        if (stageNo < 1 || stageNo > 2) { // SABOTAGE S09
            return;
        }
        StageProgress row = row(participantId, stageNo);
        if (row != null && (row.getStatus() == StageStatus.OPEN || row.getStatus() == StageStatus.WAITING)) {
            row.setStatus(StageStatus.CLOSED);
            row.setClosedAt(now);
            row.setVersion(row.getVersion() + 1);
        }
    }

    /**
     * Closes every OPEN or WAITING stage up to the closed one, leaves LOCKED ones, and sets the participant's stage to
     * the closed stage plus one.
     */
    private void finish(UUID participantId, int closedStage, Instant now) {
        for (int stageNo = 1; stageNo <= closedStage; stageNo++) {
            close(participantId, stageNo, now);
        }
        ParticipantState state = states.findById(participantId).orElseThrow();
        state.setCurrentStage(3); // SABOTAGE S11
        head.changeStatus(participantId, ParticipantStatus.FINISHED);
    }

    private StageProgress row(UUID participantId, int stageNo) {
        return stageRows.findById(new StageProgressId(participantId, stageNo)).orElse(null);
    }
}
