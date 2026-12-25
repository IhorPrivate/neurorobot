package ua.nure.neurorobot.sessions.service;

import org.springframework.stereotype.Service;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.dto.StageStatus;

/**
 * Tables d.1 and d.2 of the architecture as code. Pure: no database, no clock, no state.
 */
@Service
public class DefaultSessionStateMachine implements SessionStateMachine {

    /** Creates the machine. */
    public DefaultSessionStateMachine() {
        // stateless
    }

    @Override
    public void assertTransition(SessionState current, SessionCommand command) {
        if (!allowed(current, command)) {
            throw new IllegalTransitionException(current, command);
        }
    }

    @Override
    public SessionState transition(SessionState current, SessionCommand command) {
        assertTransition(current, command);
        long version = current.version() + 1;
        return switch (command) {
            case START -> new SessionState(SessionStatus.ACTIVE, 1, false, version);
            case PAUSE -> new SessionState(SessionStatus.ACTIVE, current.stage(), true, version);
            case RESUME -> new SessionState(SessionStatus.ACTIVE, current.stage(), false, version);
            case UNLOCK -> new SessionState(SessionStatus.ACTIVE, current.stage() + 1, current.paused(), version);
            case FINISH -> new SessionState(SessionStatus.FINISHED, current.stage() + 1, false, version);
            case CANCEL -> new SessionState(SessionStatus.CANCELLED, current.stage(), false, version);
        };
    }

    private static boolean allowed(SessionState s, SessionCommand command) {
        boolean lobby = s.status() == SessionStatus.LOBBY;
        boolean active = s.status() == SessionStatus.ACTIVE;
        return switch (command) {
            case START -> lobby;
            case PAUSE -> active && !s.paused();
            case RESUME -> active && s.paused();
            case UNLOCK -> active && s.stage() == 1; // SABOTAGE S02
            case FINISH -> active;
            case CANCEL -> lobby || active;
        };
    }

    @Override
    public GuardResult canJoin(SessionState session, int participantCount, int maxParticipants) {
        if (isOver(session)) {
            return GuardResult.deny(DenialReason.SESSION_NOT_JOINABLE);
        }
        if (participantCount >= maxParticipants) {
            return GuardResult.deny(DenialReason.SESSION_FULL);
        }
        return GuardResult.allow();
    }

    @Override
    public GuardResult canBuy(SessionState session, ParticipantActivity participant) {
        return common(session, participant);
    }

    @Override
    public GuardResult canEditArchitecture(SessionState session, ParticipantActivity participant) {
        return common(session, participant);
    }

    @Override
    public GuardResult canEditWeights(SessionState session, ParticipantActivity participant) {
        GuardResult common = common(session, participant);
        if (!common.allowed()) {
            return common;
        }
        if (!participant.weightsEditableAtStage()) {
            return GuardResult.deny(DenialReason.WEIGHT_NOT_EDITABLE);
        }
        return participant.hasModel() ? GuardResult.allow() : GuardResult.deny(DenialReason.NO_MODEL);
    }

    @Override
    public GuardResult canTrain(SessionState session, ParticipantActivity participant) {
        GuardResult common = common(session, participant);
        if (!common.allowed()) {
            return common;
        }
        return participant.hasModel() ? GuardResult.allow() : GuardResult.deny(DenialReason.NO_MODEL);
    }

    @Override
    public GuardResult canStartAttempt(SessionState session, ParticipantActivity participant) {
        GuardResult common = common(session, participant);
        if (!common.allowed()) {
            return common;
        }
        if (!participant.hasModel()) {
            return GuardResult.deny(DenialReason.NO_MODEL);
        }
        if (participant.attemptsUsed() >= participant.maxAttempts()) {
            return GuardResult.deny(DenialReason.ATTEMPT_LIMIT_REACHED);
        }
        return GuardResult.allow();
    }

    /** The rows of table d.2 that every guard shares, in order. */
    private static GuardResult common(SessionState session, ParticipantActivity participant) {
        if (isOver(session)) {
            return GuardResult.deny(DenialReason.SESSION_FINISHED);
        }
        if (session.status() == SessionStatus.LOBBY) {
            return GuardResult.deny(DenialReason.SESSION_NOT_ACTIVE);
        }
        if (session.paused()) {
            return GuardResult.deny(DenialReason.SESSION_PAUSED);
        }
        if (participant.stage() != session.stage() || participant.stageStatus() != StageStatus.OPEN) {
            return GuardResult.deny(DenialReason.STAGE_NOT_OPEN);
        }
        if (participant.attemptRunning()) {
            return GuardResult.deny(DenialReason.ATTEMPT_RUNNING);
        }
        if (participant.trainingActive()) {
            return GuardResult.deny(DenialReason.TRAINING_ACTIVE);
        }
        return GuardResult.allow();
    }

    private static boolean isOver(SessionState session) {
        return session.status() == SessionStatus.FINISHED || session.status() == SessionStatus.CANCELLED;
    }
}
