package ua.nure.neurorobot.events.api;

import java.time.Instant;
import java.util.UUID;

/** LOBBY became ACTIVE at stage 1. */
public record SessionStarted(UUID sessionId, UUID adminId, long sessionVersion, Instant occurredAt) implements SessionEvent {}
