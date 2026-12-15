package ua.nure.neurorobot.events.api;

import java.time.Instant;
import java.util.UUID;

/** A job reached COMPLETED, FAILED or CANCELLED ({@code status}); {@code outputModelId} is null unless COMPLETED. */
public record TrainingFinished(
        UUID sessionId, UUID participantId, UUID jobId, String status, int completedEpisodes, UUID outputModelId, Instant occurredAt)
        implements TrainingEvent {}
