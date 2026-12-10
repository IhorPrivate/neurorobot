package ua.nure.neurorobot.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import ua.nure.neurorobot.worlds.sdk.StrategyProfile;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;

/** Numeric proofs of specification 25.2: real training over fixed seeds raises the share of scored runs that reach the goal. */
class DqnLearningProofTest {

    private static final GridWorldFixture WORLD = new GridWorldFixture();
    private static final StrategyProfile EXPLORER = TestConfigs.profile(TrainingStrategy.EXPLORER);
    private static final TrainingListener SILENT = new TrainingListener() {
        @Override
        public void onEpisode(EpisodeSummary summary) {
            // nothing to record
        }

        @Override
        public void onCheckpoint(TrainingCheckpoint checkpoint) {
            // nothing to record
        }
    };
    private static final List<String> HAZARD_KEYS = List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right", "hazard_ahead");

    private static ModelSnapshot train(ModelSnapshot model, int stage, int episodes, long seed) {
        TrainingCheckpoint cp = new DqnTrainer().train(WORLD, stage, model, EXPLORER, TestConfigs.config(stage, EXPLORER, episodes),
                seed, null, SILENT, () -> false);
        assertThat(cp.completedEpisodes()).isEqualTo(episodes);
        return TestConfigs.snapshot(cp.architecture(), cp.parameters());
    }

    /** Trains a fresh model per seed 1..10 on level 1 and returns {successes before, successes after}. */
    private static int[] levelOneProof(List<Integer> hidden, int episodes) {
        int before = 0;
        int after = 0;
        for (int s = 1; s <= 10; s++) {
            ModelSnapshot fresh = TestConfigs.fresh(TestConfigs.BASE_KEYS, hidden, s);
            before += GreedyRun.run(WORLD, fresh, 1).success() ? 1 : 0;
            after += GreedyRun.run(WORLD, train(fresh, 1, episodes, 1000 + s), 1).success() ? 1 : 0;
        }
        return new int[] {before, after};
    }

    @Test
    @Timeout(value = 30, unit = TimeUnit.SECONDS)
    void t51_levelOneDirectModel_learnsToReachTheGoal() {
        int[] r = levelOneProof(List.of(), 40);

        // goes red when apply is skipped: no learning, the successes stay at the untrained level
        assertThat(r[1]).as("successes after (before " + r[0] + ")").isGreaterThanOrEqualTo(8).isGreaterThan(r[0]);
    }

    @Test
    @Timeout(value = 30, unit = TimeUnit.SECONDS)
    void t52_levelOneTwoHiddenNeurons_learnsToReachTheGoal() {
        int[] r = levelOneProof(List.of(2), 80);

        // goes red when the TD target is negated: the robot learns the opposite
        assertThat(r[1]).as("successes after (before " + r[0] + ")").isGreaterThanOrEqualTo(7).isGreaterThan(r[0]);
    }

    @Test
    @Timeout(value = 30, unit = TimeUnit.SECONDS)
    void t53_levelOneThreeHiddenNeurons_learnsToReachTheGoal() {
        int[] r = levelOneProof(List.of(3), 80);

        // goes red when the learning rate is replaced by 0 in apply
        assertThat(r[1]).as("successes after (before " + r[0] + ")").isGreaterThanOrEqualTo(7).isGreaterThan(r[0]);
    }

    @Test
    @Timeout(value = 30, unit = TimeUnit.SECONDS)
    void t54_levelTwoAfterLevelOne_learnsToReachTheGoal() {
        int before = 0;
        int after = 0;
        for (int s = 1; s <= 10; s++) {
            ModelSnapshot fresh = TestConfigs.fresh(TestConfigs.BASE_KEYS, List.of(), s);
            before += GreedyRun.run(WORLD, fresh, 2).success() ? 1 : 0;
            ModelSnapshot onLevelOne = train(fresh, 1, 30, 1000 + s);
            ModelSnapshot onLevelTwo = train(onLevelOne, 2, 60, 1000 + s);
            after += GreedyRun.run(WORLD, onLevelTwo, 2).success() ? 1 : 0;
        }

        // goes red when the Huber gradient is negated: the update pushes Q away from the target
        assertThat(after).as("successes after (before " + before + ")").isGreaterThanOrEqualTo(8).isGreaterThan(before);
    }

    @Test
    @Timeout(value = 30, unit = TimeUnit.SECONDS)
    void t55_hazardSensorAddedByExtendInputs_isUsedAfterTraining() {
        int successesAfter = 0;
        int hazardsBefore = 0;
        int hazardsAfter = 0;
        DenseModelFactory factory = new DenseModelFactory();
        for (int s = 1; s <= 10; s++) {
            ModelSnapshot fresh = TestConfigs.fresh(TestConfigs.BASE_KEYS, List.of(), s);
            ModelSnapshot onLevelOne = train(fresh, 1, 30, 1000 + s);
            ModelArchitecture wider = TestConfigs.architecture(HAZARD_KEYS, List.of());
            ModelSnapshot withSensor = TestConfigs.snapshot(wider,
                    factory.extendInputs(onLevelOne.architecture(), onLevelOne.parameters(), wider));
            hazardsBefore += GreedyRun.run(WORLD, withSensor, 2).hazards();

            GreedyRun.Result result = GreedyRun.run(WORLD, train(withSensor, 2, 60, 1000 + s), 2);
            successesAfter += result.success() ? 1 : 0;
            hazardsAfter += result.hazards();
        }

        // goes red when the trainer reads only the first four observation keys: the sensor weight never moves
        assertThat(successesAfter).as("successes after").isGreaterThanOrEqualTo(8);
        assertThat(hazardsAfter / 10.0).as("mean hazards after (before " + hazardsBefore / 10.0 + ")")
                .isLessThanOrEqualTo(0.5).isLessThan(hazardsBefore / 10.0);
    }

    @Test
    @Timeout(value = 30, unit = TimeUnit.SECONDS)
    void t56_greedyRun_repeatsExactlyForTheSameModel() {
        ModelSnapshot fresh = TestConfigs.fresh(TestConfigs.BASE_KEYS, List.of(2), 3);
        ModelSnapshot trained = train(fresh, 1, 40, 1003);
        ModelSnapshot allTied = TestConfigs.snapshot(fresh.architecture(), TestConfigs.params(
                new double[][] {new double[8], new double[6]}, new int[] {4, 2}, new double[][] {{0, 0}, {0, 0, 0}}));

        for (ModelSnapshot model : Arrays.asList(trained, allTied)) {
            GreedyRun.Result first = GreedyRun.run(WORLD, model, 1);
            GreedyRun.Result second = GreedyRun.run(WORLD, model, 1);

            // goes red when a tie in chooseAction is broken by a generator instead of the lower index
            assertThat(first.actions()).isNotEmpty();
            assertThat(second.actions()).isEqualTo(first.actions());
            assertThat(second.states()).isEqualTo(first.states());
        }
        assertThat(GreedyRun.run(WORLD, allTied, 1).actions()).containsOnly("MOVE_FORWARD");
    }
}
