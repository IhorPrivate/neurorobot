package ua.nure.neurorobot.sessions.service;

/**
 * The single place that decides what is allowed in which session state (tables in architecture section d).
 * Pure: no database, no clock. Services call it under the row locks of the command pipeline.
 */
public interface SessionStateMachine {

    /** @throws IllegalTransitionException when the command is not allowed in the state */
    void assertTransition(SessionState current, SessionCommand command);

    /** State after the command, with {@code version + 1}. Calls {@link #assertTransition} first. */
    SessionState transition(SessionState current, SessionCommand command);

    /** May a new participant join: LOBBY or ACTIVE, and fewer than {@code maxParticipants} participants. */
    GuardResult canJoin(SessionState session, int participantCount, int maxParticipants);

    /** May the participant buy a shop item (a training pack or an upgrade). */
    GuardResult canBuy(SessionState session, ParticipantActivity participant);

    /** May the participant replace the hidden layers or roll back to an earlier version. */
    GuardResult canEditArchitecture(SessionState session, ParticipantActivity participant);

    /** May the participant patch weights by hand. */
    GuardResult canEditWeights(SessionState session, ParticipantActivity participant);

    /** May the participant start a scored attempt. */
    GuardResult canStartAttempt(SessionState session, ParticipantActivity participant);

    /** May the participant start a training job. */
    GuardResult canTrain(SessionState session, ParticipantActivity participant);
}
