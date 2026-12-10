package ua.nure.neurorobot.events.api;

import java.time.Instant;
import java.util.UUID;

/** Something that happened in a session and was committed (or is about to commit in the same transaction). */
public sealed interface DomainEvent
        permits SessionEvent, ParticipantEvent, ModelEvent, TrainingEvent, AttemptEvent, WalletEvent, ScoreEvent {

    /** Session the event belongs to. */
    UUID sessionId();

    /** Application clock at publication. */
    Instant occurredAt();
}
