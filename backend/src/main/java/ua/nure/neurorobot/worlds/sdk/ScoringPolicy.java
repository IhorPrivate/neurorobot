package ua.nure.neurorobot.worlds.sdk;

/**
 * Coefficients of the public scoring formula (specification section 12.2).
 *
 * @param collisionPenalty quality points lost per collision
 * @param dangerPenalty    quality points lost per dangerous decision
 * @param otherPenalty     quality points lost per other mistake
 * @param qualityWeight    weight of quality in the combined score
 * @param speedWeight      weight of speed in the combined score; qualityWeight + speedWeight = 1
 */
public record ScoringPolicy(
        double collisionPenalty, double dangerPenalty, double otherPenalty, double qualityWeight, double speedWeight) {}
