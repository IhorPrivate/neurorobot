package ua.nure.neurorobot.worlds.robotics;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.worlds.sdk.RunMode;
import ua.nure.neurorobot.worlds.sdk.StepResult;

/** Two instances and repeated runs in one JVM give the same results. */
class DeterminismTest {

    private static List<StepResult> runs(RoboticsWorld world) {
        List<StepResult> all = new ArrayList<>();
        all.addAll(Play.scored(world, 2, "FFLRFFFFLFFFF").steps());
        all.addAll(Play.scored(world, 2, "FFLRFLFFFFRFF").steps());
        all.addAll(Play.scored(world, 2, "FFFFFFFLFFFFF").steps());
        all.addAll(Play.play(world, 2, RunMode.TRAINING, 37L, "FLRFFLRFLF").steps());
        return all;
    }

    @Test
    @DisplayName("T43 two RoboticsWorld instances, and the same instance twice, give equal runs, digests and manifests")
    void instances_areIndependentAndDeterministic() {
        RoboticsWorld first = new RoboticsWorld();
        RoboticsWorld second = new RoboticsWorld();

        List<StepResult> firstRuns = runs(first);

        assertThat(runs(second)).isEqualTo(firstRuns);
        assertThat(runs(first)).isEqualTo(firstRuns);
        assertThat(second.manifest()).isEqualTo(first.manifest());
        assertThat(second.environmentDigest(1001L, 1)).isEqualTo(first.environmentDigest(1001L, 1));
        assertThat(second.environmentDigest(2002L, 2)).isEqualTo(first.environmentDigest(2002L, 2));
        assertThat(second.scene(2002L, 2)).isEqualTo(first.scene(2002L, 2));
        // red when a static mutable cache (for example of visited cells) leaks between runs or instances
    }
}
