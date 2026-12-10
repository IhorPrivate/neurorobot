package ua.nure.neurorobot.events.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** A scored attempt was settled. {@code status} is SUCCESS, FAILURE or ABORTED; {@code combinedScore} is null for ABORTED. */
public record AttemptFinished(
        UUID sessionId,
        UUID participantId,
        UUID attemptId,
        int stageNo,
        int attemptNo,
        String status,
        BigDecimal combinedScore,
        boolean newBest,
        Instant occurredAt)
        implements AttemptEvent {}
