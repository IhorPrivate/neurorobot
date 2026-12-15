package ua.nure.neurorobot.events.api;

import java.time.Instant;
import java.util.UUID;

/** Global pause began. */
public record SessionPaused(UUID sessionId, UUID adminId, long sessionVersion, Instant occurredAt) implements SessionEvent {}
