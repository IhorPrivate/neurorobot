package ua.nure.neurorobot.participants.service;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.participants.dto.ParticipantStatus;
import ua.nure.neurorobot.participants.model.Participant;
import ua.nure.neurorobot.participants.model.ParticipantState;
import ua.nure.neurorobot.participants.model.StageProgress;
import ua.nure.neurorobot.participants.model.StageProgressId;
import ua.nure.neurorobot.participants.repository.ParticipantRepository;
import ua.nure.neurorobot.participants.repository.ParticipantStateRepository;
import ua.nure.neurorobot.participants.repository.StageProgressRepository;
import ua.nure.neurorobot.sessions.dto.StageStatus;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionWorld;

/**
 * The mutable head of a participant. {@link #mutate} locks and bumps the version once; the setters run inside a
 * transaction that already holds the locks and never change the version.
 */
@Service
public class DefaultParticipantStateService implements ParticipantStateService {

    private final StateHead head;
    private final ParticipantRepository participants;
    private final ParticipantStateRepository states;
    private final StageProgressRepository stageRows;
    private final SessionQuery sessions;
    private final ParticipantStatusPublisher statusPublisher;
    private final Clock clock;

    DefaultParticipantStateService(StateHead head, ParticipantRepository participants, ParticipantStateRepository states,
                                   StageProgressRepository stageRows, SessionQuery sessions,
                                   ParticipantStatusPublisher statusPublisher, Clock clock) {
        this.head = head;
        this.participants = participants;
        this.states = states;
        this.stageRows = stageRows;
        this.sessions = sessions;
        this.statusPublisher = statusPublisher;
        this.clock = clock;
    }

    @Override
    @Transactional
    public <R> R mutate(UUID participantId, Function<PlayerContext, R> change) {
        StateHead.Locked locked = head.lock(participantId);
        PlayerContext context = head.bumpOnce(locked);
        return change.apply(context);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void setCurrentModel(UUID participantId, UUID modelId) {
        ParticipantState state = state(participantId);
        state.setCurrentModelId(modelId);
        touch(state);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void setActiveAttempt(UUID participantId, UUID attemptId) {
        ParticipantState state = state(participantId);
        state.setActiveAttemptId(attemptId);
        touch(state);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void setActiveTraining(UUID participantId, UUID trainingJobId) {
        ParticipantState state = state(participantId);
        state.setActiveTrainingJobId(trainingJobId);
        touch(state);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public int adjustBalance(UUID participantId, int delta) {
        ParticipantState state = state(participantId);
        int balance = state.getWalletBalance() + delta;
        if (balance < 0) {
            throw new ApiException(ProblemCode.INSUFFICIENT_BALANCE, "The balance is too low.");
        }
        state.setWalletBalance(balance);
        touch(state);
        return balance;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public int registerAttemptStart(UUID participantId, int stageNo) {
        Participant participant = participant(participantId);
        SessionWorld world = sessions.world(participant.getSessionId());
        StageProgress row = row(participantId, stageNo);
        int limit = head.maxAttempts(world.worldKey(), world.worldVersion(), stageNo);
        if (row.getAttemptsUsed() >= limit) {
            throw new ApiException(ProblemCode.ATTEMPT_LIMIT_REACHED, "No scored attempts are left at this stage.");
        }
        row.setAttemptsUsed(row.getAttemptsUsed() + 1);
        row.setVersion(row.getVersion() + 1);
        return row.getAttemptsUsed();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void markStageWaiting(UUID participantId, int stageNo) {
        Participant participant = participant(participantId);
        StageProgress row = row(participantId, stageNo);
        if (row.getStatus() != StageStatus.OPEN) {
            throw new ApiException(ProblemCode.STAGE_NOT_OPEN, "The stage is not open.");
        }
        row.setStatus(StageStatus.WAITING);
        row.setVersion(row.getVersion() + 1);
        participant.setStatus(ParticipantStatus.WAITING);
        statusPublisher.publish(participantId, ParticipantStatusPublisher.StatusChange.WAITING);
    }

    private ParticipantState state(UUID participantId) {
        return states.lockById(participantId).orElseThrow(DefaultParticipantStateService::notFound);
    }

    private Participant participant(UUID participantId) {
        return participants.findById(participantId).orElseThrow(DefaultParticipantStateService::notFound);
    }

    private StageProgress row(UUID participantId, int stageNo) {
        return stageRows.findById(new StageProgressId(participantId, stageNo))
                .orElseThrow(() -> new ApiException(ProblemCode.STAGE_NOT_OPEN, "The stage does not exist."));
    }

    private void touch(ParticipantState state) {
        Instant now = clock.instant();
        state.setUpdatedAt(now);
    }

    private static ApiException notFound() {
        return new ApiException(ProblemCode.PARTICIPANT_NOT_FOUND, "The participant does not exist.");
    }
}
