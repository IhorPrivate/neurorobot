package ua.nure.neurorobot.events.api;

import java.time.Instant;
import java.util.UUID;

/** The session ended normally; {@code closedStage} is the stage that was open. */
public record SessionFinished(UUID sessionId, UUID adminId, long sessionVersion, int closedStage, Instant occurredAt)
        implements SessionEvent {}
