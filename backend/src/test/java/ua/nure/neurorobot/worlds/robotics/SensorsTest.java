package ua.nure.neurorobot.worlds.robotics;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.worlds.sdk.EnvironmentState;
import ua.nure.neurorobot.worlds.sdk.Observation;
import ua.nure.neurorobot.worlds.sdk.RunMode;

/** Sensor values of contract section 4 at hand-built poses. */
class SensorsTest {

    private final RoboticsWorld world = new RoboticsWorld();

    private Observation observeAt(int stage, int x, int y, Heading heading, List<String> collected) {
        GridState state = new GridState(stage, RunMode.SCORED, x, y, heading, collected, List.of(), 0, 0, 0, List.of(), 0);
        return world.observe(new EnvironmentState(0, false, state.toData()));
    }

    @Test
    @DisplayName("T24 observe gives wall, goal, lateral, hazard and bonus values at hand-built poses; keys are the 6 manifest keys")
    void observe_atPoses() {
        assertThat(observeAt(1, 0, 4, Heading.E, List.of()).keys())
                .containsExactly("wall_ahead", "goal_ahead", "goal_left", "goal_right", "hazard_ahead", "bonus_side");

        assertThat(observeAt(1, 0, 4, Heading.E, List.of()).featureValues()).containsExactly(0, 1, 1, 0, 0, 0);
        assertThat(observeAt(1, 5, 4, Heading.E, List.of()).featureValues()).containsExactly(1, 0, 1, 0, 0, 0);
        assertThat(observeAt(1, 5, 4, Heading.N, List.of()).featureValues()).containsExactly(0, 1, 0, 0, 0, 0);
        assertThat(observeAt(1, 1, 2, Heading.N, List.of()).featureValues()).containsExactly(1, 1, 0, 1, 0, 0);

        assertThat(observeAt(2, 2, 6, Heading.E, List.of()).featureValues()).containsExactly(0, 1, 1, 0, 1, 0);
        assertThat(observeAt(2, 4, 5, Heading.E, List.of()).featureValues()).containsExactly(0, 1, 1, 0, 0, -1);
        assertThat(observeAt(2, 4, 3, Heading.E, List.of()).featureValues()).containsExactly(0, 1, 1, 0, 0, 1);
        assertThat(observeAt(2, 4, 5, Heading.E, List.of("b2")).featureValues()).containsExactly(0, 1, 1, 0, 0, 0);
        // red when the lateral offset is computed with the left vector (goal_left and goal_right swap)
    }
}
