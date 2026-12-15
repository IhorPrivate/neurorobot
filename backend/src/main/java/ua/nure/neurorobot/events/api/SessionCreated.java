package ua.nure.neurorobot.events.api;

import java.time.Instant;
import java.util.UUID;

/** A session was created in LOBBY. */
public record SessionCreated(UUID sessionId, UUID adminId, long sessionVersion, String worldKey, String worldVersion, Instant occurredAt)
        implements SessionEvent {}
