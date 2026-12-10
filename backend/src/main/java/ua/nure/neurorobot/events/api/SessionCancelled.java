package ua.nure.neurorobot.events.api;

import java.time.Instant;
import java.util.UUID;

/** The session was abandoned or expired; {@code closedStage} is 0 when it never started. */
public record SessionCancelled(UUID sessionId, UUID adminId, long sessionVersion, int closedStage, Instant occurredAt)
        implements SessionEvent {}
