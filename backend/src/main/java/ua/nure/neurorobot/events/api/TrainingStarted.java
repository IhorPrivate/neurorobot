package ua.nure.neurorobot.events.api;

import java.time.Instant;
import java.util.UUID;

/** A job was bought and queued. {@code strategy} is a TrainingStrategy name. */
public record TrainingStarted(
        UUID sessionId, UUID participantId, UUID jobId, String strategy, String packKey, int episodes, int cost, Instant occurredAt)
        implements TrainingEvent {}
