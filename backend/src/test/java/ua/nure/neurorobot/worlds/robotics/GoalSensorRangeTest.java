package ua.nure.neurorobot.worlds.robotics;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.worlds.sdk.EnvironmentState;
import ua.nure.neurorobot.worlds.sdk.RunMode;

/** The range of the goal sensors (contract section 4): level 4 only, silent farther than 4 cells from the goal. */
class GoalSensorRangeTest {

    private final RoboticsWorld world = new RoboticsWorld();

    private double[] observe(int stage, RunMode mode, int x, int y, Heading heading, int map) {
        GridState state = new GridState(stage, mode, x, y, heading, List.of(), List.of(), 0, 0, 0, List.of(), map);
        return world.observe(new EnvironmentState(0, false, state.toData())).featureValues();
    }

    private double[] scored(int stage, int x, int y, Heading heading) {
        return observe(stage, RunMode.SCORED, x, y, heading, 0);
    }

    @Test
    @DisplayName("W09 level 4: the goal keys answer at distance 4 and are silent at distance 5, in both run modes")
    void range_isInclusive() {
        for (RunMode mode : RunMode.values()) {
            assertThat(observe(4, mode, 8, 2, Heading.N, 0)).containsExactly(0, 1, 0, 1, 0, 0);
            assertThat(observe(4, mode, 7, 2, Heading.N, 0)).containsExactly(0, 0, 0, 0, 0, 0);
        }
        // red when > is written as >=
    }

    @Test
    @DisplayName("W10 level 4: beyond the range the other keys still answer; inside it the sensors work")
    void range_changesNoOtherKey() {
        assertThat(scored(4, 3, 0, Heading.E)).containsExactly(1, 0, 0, 0, 0, 0);
        assertThat(scored(4, 5, 0, Heading.E)).containsExactly(0, 0, 0, 0, 1, 0);
        assertThat(scored(4, 7, 3, Heading.E)).containsExactly(0, 0, 0, 0, 1, 1);
        assertThat(scored(4, 10, 3, Heading.N)).containsExactly(0, 1, 0, 0, 0, -1);
        // red when the range sets all six values to 0
    }

    @Test
    @DisplayName("W11 no range outside level 4: start poses of levels 3 and 5 and its practice maps; level 4 start is silent")
    void range_belongsToLevelFourOnly() {
        assertThat(scored(3, 0, 7, Heading.E)).containsExactly(0, 1, 1, 0, 1, 0);
        assertThat(scored(5, 0, 7, Heading.E)).containsExactly(0, 1, 1, 0, 0, 0);
        assertThat(observe(5, RunMode.TRAINING, 0, 7, Heading.E, 1)).containsExactly(0, 1, 1, 0, 0, 0);
        assertThat(observe(5, RunMode.TRAINING, 0, 7, Heading.E, 2)).containsExactly(0, 1, 1, 0, 0, 0);
        assertThat(scored(4, 0, 7, Heading.E)).containsExactly(0, 0, 0, 0, 0, 0);
        // red when goalSensorRange answers 4 for stage 5 too
    }
}
