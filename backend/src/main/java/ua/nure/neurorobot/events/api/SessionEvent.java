package ua.nure.neurorobot.events.api;

import java.util.UUID;

/** Life-cycle events of a session. {@code adminId} is null when the system acted (expiry). */
public sealed interface SessionEvent extends DomainEvent
        permits SessionCreated, SessionStarted, SessionPaused, SessionResumed, StageUnlocked, SessionFinished, SessionCancelled {

    /** The teacher who issued the command, or null. */
    UUID adminId();

    /** Session version after the command. */
    long sessionVersion();
}
