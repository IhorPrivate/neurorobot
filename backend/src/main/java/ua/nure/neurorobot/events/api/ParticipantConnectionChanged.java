package ua.nure.neurorobot.events.api;

import java.time.Instant;
import java.util.UUID;

/** The first socket of a participant connected, or the last one disconnected. Published by {@code realtime}. */
public record ParticipantConnectionChanged(UUID sessionId, UUID participantId, boolean connected, Instant occurredAt)
        implements ParticipantEvent {}
