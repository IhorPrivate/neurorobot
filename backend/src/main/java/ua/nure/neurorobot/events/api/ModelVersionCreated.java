package ua.nure.neurorobot.events.api;

import java.time.Instant;
import java.util.UUID;

/** A new model version was stored and made current. {@code origin} is a ModelOrigin name. */
public record ModelVersionCreated(UUID sessionId, UUID participantId, UUID modelId, int revision, String origin, int stageNo, Instant occurredAt)
        implements ModelEvent {}
