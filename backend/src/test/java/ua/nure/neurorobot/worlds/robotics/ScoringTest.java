package ua.nure.neurorobot.worlds.robotics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.worlds.sdk.ScoreResult;
import ua.nure.neurorobot.worlds.sdk.ScoredRun;

/** Scoring of contract section 13: values, rounding, floor, cap and failure. */
class ScoringTest {

    private final RoboticsWorld world = new RoboticsWorld();

    private ScoreResult score(boolean success, int ticks, int collisions, int dangers, int others, int stage) {
        return world.score(new ScoredRun(success, ticks, collisions, dangers, others, Play.challengeSeed(stage), stage));
    }

    @Test
    @DisplayName("T33 level 1, 9 ticks, no mistake: 100.000 / 100.000 / 100.000, simulatedTicks 9, mistakes 0")
    void score_baseCase() {
        ScoreResult result = score(true, 9, 0, 0, 0, 1);

        Play.assertScore(result, "100.000", "100.000", "100.000");
        assertThat(result.simulatedTicks()).isEqualTo(9);
        assertThat(result.mistakes()).isEqualTo(0);
        // twice the minimum: speed 50 on level 1 (against the tick limit 30 it would still be capped at 100)
        Play.assertScore(score(true, 18, 0, 0, 0, 1), "100.000", "50.000", "75.000");
        // red when speed is computed against the tick limit instead of the theoretical minimum
    }

    @Test
    @DisplayName("T34 level 2, 15 ticks, no mistake: 100.000 / 86.667 / 93.333, combined from the unrounded values")
    void score_combinedFromUnroundedValues() {
        Play.assertScore(score(true, 15, 0, 0, 0, 2), "100.000", "86.667", "93.333");
        // red when combined is built from the rounded quality and speed (93.334)
    }

    @Test
    @DisplayName("T35 coefficients 12/6/3: 88/100/94, 76/86.667/81.333 and 97/100/98.5")
    void score_appliesPenaltyCoefficients() {
        Play.assertScore(score(true, 13, 0, 2, 0, 2), "88.000", "100.000", "94.000");
        Play.assertScore(score(true, 15, 2, 0, 0, 2), "76.000", "86.667", "81.333");
        Play.assertScore(score(true, 9, 0, 0, 1, 1), "97.000", "100.000", "98.500");
        // red when otherPenalty is read as dangerPenalty (the third case would give 94 / 97)
    }

    @Test
    @DisplayName("T36 level 2, 32 ticks, no mistake: speed 40.625 and combined 70.313 (half-up of 70.3125)")
    void score_roundsHalfUp() {
        Play.assertScore(score(true, 32, 0, 0, 0, 2), "100.000", "40.625", "70.313");
        // red when rounding is HALF_EVEN (70.312)
    }

    @Test
    @DisplayName("T37 level 1, 18 ticks, 9 collisions: quality floors at 0.000, speed 50.000, combined 25.000")
    void score_qualityFloorsAtZero() {
        Play.assertScore(score(true, 18, 9, 0, 0, 1), "0.000", "50.000", "25.000");
        // red when max(0, ...) is removed (quality -8)
    }

    @Test
    @DisplayName("T38 level 1, 8 ticks (faster than the minimum): speed is capped at 100.000")
    void score_speedCapsAtHundred() {
        Play.assertScore(score(true, 8, 0, 0, 0, 1), "100.000", "100.000", "100.000");
        // red when min(100, ...) is removed (speed 112.5)
    }

    @Test
    @DisplayName("T39 a failed run scores quality null, speed null, combined 0.000 (scale 3), mistakes 6, ticks kept")
    void score_failedRunIsZero() {
        ScoreResult result = score(false, 30, 1, 2, 3, 1);

        assertThat(result.success()).isFalse();
        assertThat(result.quality()).isNull();
        assertThat(result.speed()).isNull();
        assertThat(result.combined()).isEqualByComparingTo("0.000");
        assertThat(result.combined().scale()).isEqualTo(3);
        assertThat(result.mistakes()).isEqualTo(6);
        assertThat(result.simulatedTicks()).isEqualTo(30);
        assertThat(score(false, 4, 0, 0, 0, 2).simulatedTicks()).isEqualTo(4);
        // red when speed is computed for a failure (speed would not be null)
    }

    @Test
    @DisplayName("T40 a successful run with 0 ticks throws")
    void score_successWithZeroTicks_throws() {
        assertThatThrownBy(() -> score(true, 0, 0, 0, 0, 1)).isInstanceOf(IllegalArgumentException.class);
        // red when the guard is removed (division by zero gives an infinite speed that is capped to 100)
    }
}
