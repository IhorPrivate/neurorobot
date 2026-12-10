package ua.nure.neurorobot.events.api;

import java.time.Instant;
import java.util.UUID;

/** Global pause ended after {@code pausedForMs}. */
public record SessionResumed(UUID sessionId, UUID adminId, long sessionVersion, long pausedForMs, Instant occurredAt)
        implements SessionEvent {}
