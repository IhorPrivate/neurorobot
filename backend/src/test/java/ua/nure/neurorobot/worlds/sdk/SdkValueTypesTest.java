package ua.nure.neurorobot.worlds.sdk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.worlds.robotics.RoboticsWorld;

/** Helpers of the sdk value types that the ai module relies on, with the numbers of the robotics manifest. */
class SdkValueTypesTest {

    private static final double TOLERANCE = 1e-12;

    private final WorldManifest manifest = new RoboticsWorld().manifest();

    private StrategyProfile profile(TrainingStrategy strategy) {
        return manifest.strategies().stream().filter(p -> p.strategy() == strategy).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("T44 epsilonAt, strategy rewards, categoryOf and Observation.select give the contract numbers")
    void sdkHelpers() {
        StrategyProfile explorer = profile(TrainingStrategy.EXPLORER);
        StrategyProfile cautious = profile(TrainingStrategy.CAUTIOUS);
        StrategyProfile seeker = profile(TrainingStrategy.REWARD_SEEKER);
        RewardPolicy rewards = manifest.rewardPolicy();

        assertThat(explorer.epsilonAt(24, 60)).isCloseTo(0.575, within(TOLERANCE));
        assertThat(explorer.epsilonAt(48, 60)).isCloseTo(0.15, within(TOLERANCE));
        assertThat(explorer.epsilonAt(59, 60)).isCloseTo(0.15, within(TOLERANCE));
        assertThat(cautious.epsilonAt(15, 60)).isCloseTo(0.325, within(TOLERANCE));

        assertThat(rewards.reward(List.of("COLLISION", "STEP"), cautious)).isCloseTo(-0.62, within(TOLERANCE));
        assertThat(rewards.reward(List.of("HAZARD", "PROGRESS", "STEP"), cautious)).isCloseTo(-0.72, within(TOLERANCE));
        assertThat(rewards.reward(List.of("BONUS", "PROGRESS", "STEP"), seeker)).isCloseTo(0.63, within(TOLERANCE));
        assertThat(rewards.reward(List.of("GOAL", "REVISIT", "STEP"), explorer)).isCloseTo(0.93, within(TOLERANCE));

        assertThat(rewards.categoryOf("COLLISION")).isEqualTo(OutcomeCategory.COLLISION);
        assertThat(rewards.categoryOf("BONUS")).isEqualTo(OutcomeCategory.BONUS);
        assertThat(rewards.categoryOf("X")).isEqualTo(OutcomeCategory.NEUTRAL);

        Observation observation = new Observation(List.of("a", "b", "c"), new double[] {0.1, 0.2, 0.3});
        assertThat(observation.select(List.of("c", "a"))).containsExactly(0.3, 0.1);
        assertThat(observation.select(List.of("b"))).containsExactly(0.2);
        // red when multiplier() returns 1 for DANGER (the cautious hazard reward would be -0.28, not -0.72)
    }
}
