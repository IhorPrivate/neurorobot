package ua.nure.neurorobot.worlds.robotics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.worlds.sdk.ArchitectureSpec;
import ua.nure.neurorobot.worlds.sdk.WorldRuleViolationException;

/** validateArchitecture: allowed topologies and the rule violations. */
class ArchitectureRuleTest {

    private static final List<String> BASE = List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right");

    private final RoboticsWorld world = new RoboticsWorld();

    private static List<String> keys(String... extra) {
        List<String> keys = new ArrayList<>(BASE);
        keys.addAll(List.of(extra));
        return keys;
    }

    private void assertAccepted(List<String> keys, List<Integer> hidden, int stage) {
        assertThatCode(() -> world.validateArchitecture(new ArchitectureSpec(keys, hidden), stage))
                .as("keys %s hidden %s stage %d", keys, hidden, stage)
                .doesNotThrowAnyException();
    }

    private void assertRejected(List<String> keys, List<Integer> hidden, int stage) {
        WorldRuleViolationException thrown = null;
        try {
            world.validateArchitecture(new ArchitectureSpec(keys, hidden), stage);
        } catch (WorldRuleViolationException e) {
            thrown = e;
        }
        assertThat(thrown).as("keys %s hidden %s stage %d", keys, hidden, stage).isNotNull();
        assertThat(thrown.rule()).isEqualTo("ARCHITECTURE_NOT_ALLOWED");
    }

    @Test
    @DisplayName("T41 validateArchitecture accepts [], [2], [3] on level 1 and the sensor subsets in manifest order on level 2")
    void validateArchitecture_acceptsAllowedTopologies() {
        assertAccepted(BASE, List.of(), 1);
        assertAccepted(BASE, List.of(2), 1);
        assertAccepted(BASE, List.of(3), 1);
        assertAccepted(BASE, List.of(), 2);
        assertAccepted(keys("hazard_ahead"), List.of(), 2);
        assertAccepted(keys("bonus_side"), List.of(2), 2);
        assertAccepted(keys("hazard_ahead", "bonus_side"), List.of(3), 2);
        // red when sensor keys are rejected on level 2
    }

    @Test
    @DisplayName("T42 validateArchitecture rejects bad hidden layers and bad key lists with rule ARCHITECTURE_NOT_ALLOWED")
    void validateArchitecture_rejectsViolations() {
        assertRejected(BASE, List.of(4), 1);
        assertRejected(BASE, List.of(2, 2), 2);
        assertRejected(keys("hazard_ahead"), List.of(), 1);
        assertRejected(List.of("goal_ahead", "wall_ahead", "goal_left", "goal_right"), List.of(), 1);
        assertRejected(List.of("wall_ahead", "goal_ahead", "goal_left"), List.of(), 2);
        assertRejected(keys("mystery"), List.of(), 2);
        assertRejected(keys("hazard_ahead", "hazard_ahead"), List.of(), 2);
        assertRejected(keys("bonus_side", "hazard_ahead"), List.of(), 2);
        // red when the key-order check is removed (a reordered or duplicated list would pass)
    }

    @Test
    @DisplayName("W22 levels 3 to 5 accept [], [2], [3] with and without the sensors; [4] and a reordered sensor pair are refused")
    void validateArchitecture_onTheNewLevels() {
        for (int stage = 3; stage <= 5; stage++) {
            for (List<Integer> hidden : List.of(List.<Integer>of(), List.of(2), List.of(3))) {
                assertAccepted(BASE, hidden, stage);
                assertAccepted(keys("hazard_ahead"), hidden, stage);
                assertAccepted(keys("hazard_ahead", "bonus_side"), hidden, stage);
            }
            assertRejected(BASE, List.of(4), stage);
            assertRejected(keys("bonus_side", "hazard_ahead"), List.of(), stage);
        }
        // red when level 4 allows only []
    }
}
