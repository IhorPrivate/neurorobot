package ua.nure.neurorobot.worlds.robotics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.worlds.sdk.EnvironmentState;
import ua.nure.neurorobot.worlds.sdk.RunMode;

/** Start states (contract sections 9 and 16). */
class InitialStateTest {

    private final RoboticsWorld world = new RoboticsWorld();

    @Test
    @DisplayName("T25 SCORED initial state: tick 0, not ended, the 11 data keys in order with the contract values")
    void scored_initialState_hasContractShape() {
        EnvironmentState one = world.initialState(1001L, 1, RunMode.SCORED);
        EnvironmentState two = world.initialState(2002L, 2, RunMode.SCORED);

        assertThat(one.tick()).isEqualTo(0);
        assertThat(one.ended()).isFalse();
        assertThat(new ArrayList<>(one.data().keySet())).containsExactly("stage", "mode", "x", "y", "heading",
                "collectedBonusIds", "visited", "collisions", "dangerousDecisions", "otherMistakes", "seen");
        assertThat(new ArrayList<>(one.data().values())).containsExactly(
                1, "SCORED", 0, 4, "E", List.of(), List.of(24), 0, 0, 0, List.of(97));
        assertThat(two.data().get("stage")).isEqualTo(2);
        assertThat(two.data().get("x")).isEqualTo(0);
        assertThat(two.data().get("y")).isEqualTo(6);
        assertThat(two.data().get("visited")).isEqualTo(List.of(48));
        assertThat(two.data().get("seen")).isEqualTo(List.of(772));
        // red when the heading index of E is taken as 0 (seen would be 96 and 768)
    }

    @Test
    @DisplayName("T26 TRAINING: seed 0 is the level start; seeds 1..200 never start on wall, hazard, goal or bonus; the seed decides")
    void training_startPoseFollowsSeed() {
        for (int stage = 1; stage <= 2; stage++) {
            GridMap map = RoboticsMaps.forStage(stage);
            EnvironmentState start = world.initialState(0L, stage, RunMode.TRAINING);
            assertThat(start.data().get("x")).isEqualTo(map.start().x());
            assertThat(start.data().get("y")).isEqualTo(map.start().y());
            assertThat(start.data().get("heading")).isEqualTo("E");

            Set<String> poses = new HashSet<>();
            for (long seed = 1; seed <= 200; seed++) {
                EnvironmentState state = world.initialState(seed, stage, RunMode.TRAINING);
                Map<String, Object> data = state.data();
                Cell cell = new Cell((Integer) data.get("x"), (Integer) data.get("y"));
                assertThat(map.blocked(cell)).as("seed %d stage %d is on a wall", seed, stage).isFalse();
                assertThat(map.hazard(cell)).as("seed %d stage %d is on a hazard", seed, stage).isFalse();
                assertThat(cell.equals(map.goal())).as("seed %d stage %d is on the goal", seed, stage).isFalse();
                assertThat(map.bonusIndex(cell)).as("seed %d stage %d is on a bonus", seed, stage).isEqualTo(-1);
                assertThat(data.get("seen")).isEqualTo(List.of());
                assertThat(data.get("visited")).isEqualTo(List.of(cell.index(map.width())));
                assertThat(world.initialState(seed, stage, RunMode.TRAINING)).isEqualTo(state);
                assertThat(world.step(state, "MOVE_FORWARD").nextState().tick()).isEqualTo(1);
                poses.add(cell + "/" + data.get("heading"));
            }
            assertThat(poses.size()).isGreaterThanOrEqualTo(2);
        }
        // red when the random pose ignores the seed (all poses equal, or seed 0 not the start)
    }

    @Test
    @DisplayName("W24 T27 initialState rejects stage 0 and 6 and the seeds -1 and 2^53")
    void initialState_rejectsOutOfRangeInput() {
        assertThatThrownBy(() -> world.initialState(1001L, 0, RunMode.SCORED)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> world.initialState(1001L, 6, RunMode.SCORED)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> world.initialState(-1L, 1, RunMode.TRAINING)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> world.initialState(1L << 53, 1, RunMode.SCORED)).isInstanceOf(IllegalArgumentException.class);
        // red when the stage check is removed (stage 6 would fail later or not at all)
    }
}
