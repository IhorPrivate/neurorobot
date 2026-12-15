package ua.nure.neurorobot.events.api;

import java.time.Instant;
import java.util.UUID;

/** A scored attempt started with a frozen model. */
public record AttemptStarted(
        UUID sessionId, UUID participantId, UUID attemptId, int stageNo, int attemptNo, UUID modelId, Instant occurredAt)
        implements AttemptEvent {}
