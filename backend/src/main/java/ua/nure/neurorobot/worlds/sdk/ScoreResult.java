package ua.nure.neurorobot.worlds.sdk;

import java.math.BigDecimal;

/**
 * Rating of one scored run, each value rounded half-up to 3 decimals.
 *
 * @param success        the goal was reached
 * @param quality        0..100, null when not successful
 * @param speed          0..100, null when not successful
 * @param combined       qualityWeight * quality + speedWeight * speed from the unrounded values; 0 when not successful
 * @param simulatedTicks ticks of the run
 * @param mistakes       collisions + dangerous decisions + other mistakes
 */
public record ScoreResult(
        boolean success, BigDecimal quality, BigDecimal speed, BigDecimal combined, int simulatedTicks, int mistakes) {}
