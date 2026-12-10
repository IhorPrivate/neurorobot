package ua.nure.neurorobot.sessions.service;

import org.springframework.stereotype.Service;

/**
 * Skeleton stand-in for {@link SessionStateMachine} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/06-sessions} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubSessionStateMachine implements SessionStateMachine {

    @Override
    public void assertTransition(SessionState current, SessionCommand command) {
        throw new UnsupportedOperationException("SessionStateMachine.assertTransition is not implemented yet (feature/06-sessions)");
    }

    @Override
    public SessionState transition(SessionState current, SessionCommand command) {
        throw new UnsupportedOperationException("SessionStateMachine.transition is not implemented yet (feature/06-sessions)");
    }

    @Override
    public GuardResult canJoin(SessionState session, int participantCount, int maxParticipants) {
        throw new UnsupportedOperationException("SessionStateMachine.canJoin is not implemented yet (feature/06-sessions)");
    }

    @Override
    public GuardResult canBuy(SessionState session, ParticipantActivity participant) {
        throw new UnsupportedOperationException("SessionStateMachine.canBuy is not implemented yet (feature/06-sessions)");
    }

    @Override
    public GuardResult canEditArchitecture(SessionState session, ParticipantActivity participant) {
        throw new UnsupportedOperationException("SessionStateMachine.canEditArchitecture is not implemented yet (feature/06-sessions)");
    }

    @Override
    public GuardResult canEditWeights(SessionState session, ParticipantActivity participant) {
        throw new UnsupportedOperationException("SessionStateMachine.canEditWeights is not implemented yet (feature/06-sessions)");
    }

    @Override
    public GuardResult canStartAttempt(SessionState session, ParticipantActivity participant) {
        throw new UnsupportedOperationException("SessionStateMachine.canStartAttempt is not implemented yet (feature/06-sessions)");
    }

    @Override
    public GuardResult canTrain(SessionState session, ParticipantActivity participant) {
        throw new UnsupportedOperationException("SessionStateMachine.canTrain is not implemented yet (feature/06-sessions)");
    }
}
