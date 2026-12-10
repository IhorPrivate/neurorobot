package ua.nure.neurorobot.events.api;

import java.time.Instant;
import java.util.UUID;

/** {@code closedStage} was closed for everyone and {@code openedStage} opened. */
public record StageUnlocked(UUID sessionId, UUID adminId, long sessionVersion, int closedStage, int openedStage, Instant occurredAt)
        implements SessionEvent {}
