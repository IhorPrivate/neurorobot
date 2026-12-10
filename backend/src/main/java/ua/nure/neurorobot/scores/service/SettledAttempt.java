package ua.nure.neurorobot.scores.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** A settled attempt as scoring needs it. Quality and speed are null unless successful. */
public record SettledAttempt(
        UUID sessionId,
        UUID participantId,
        UUID attemptId,
        int stageNo,
        int attemptNo,
        boolean success,
        BigDecimal quality,
        BigDecimal speed,
        BigDecimal combined,
        int simulatedTicks,
        Instant finishedAt) {}
