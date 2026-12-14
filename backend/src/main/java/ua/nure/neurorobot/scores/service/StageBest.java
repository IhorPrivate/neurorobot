package ua.nure.neurorobot.scores.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * The best successful attempt of one pupil in one stage, as the rules see it.
 *
 * @param stageNo        stage number, 1 or 2
 * @param attemptId      id of the attempt that holds the best
 * @param attemptNo      number of that attempt within the stage
 * @param quality        quality of the attempt
 * @param speed          speed of the attempt
 * @param combined       combined score of the attempt
 * @param simulatedTicks simulated ticks the attempt took
 * @param achievedAt     moment the attempt was settled
 */
record StageBest(int stageNo, UUID attemptId, int attemptNo, BigDecimal quality, BigDecimal speed,
        BigDecimal combined, int simulatedTicks, Instant achievedAt) {
}
