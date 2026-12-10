package ua.nure.neurorobot.worlds.robotics;

import java.math.BigDecimal;
import java.math.RoundingMode;
import ua.nure.neurorobot.worlds.sdk.ScoreResult;
import ua.nure.neurorobot.worlds.sdk.ScoredRun;
import ua.nure.neurorobot.worlds.sdk.ScoringPolicy;

/** Scoring of a finished scored run (contract section 13). */
final class RoboticsScoring {

    private RoboticsScoring() {}

    /**
     * Scores a run.
     *
     * @param minTicks theoretical minimum of ticks of the level
     * @throws IllegalArgumentException for a successful run with {@code ticks <= 0}
     */
    static ScoreResult score(ScoredRun run, ScoringPolicy policy, int minTicks) {
        int mistakes = run.collisions() + run.dangerousDecisions() + run.otherMistakes();
        if (!run.success()) {
            return new ScoreResult(false, null, null, round(0.0), run.ticks(), mistakes);
        }
        if (run.ticks() <= 0) {
            throw new IllegalArgumentException("a successful run needs at least one tick");
        }
        double quality = Math.max(
                0.0,
                100.0
                        - policy.collisionPenalty() * run.collisions()
                        - policy.dangerPenalty() * run.dangerousDecisions()
                        - policy.otherPenalty() * run.otherMistakes());
        double speed = Math.min(100.0, Math.max(0.0, 100.0 * minTicks / run.ticks()));
        double combined = policy.qualityWeight() * quality + policy.speedWeight() * speed;
        return new ScoreResult(true, round(quality), round(speed), round(combined), run.ticks(), mistakes);
    }

    private static BigDecimal round(double value) {
        return BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP);
    }
}
