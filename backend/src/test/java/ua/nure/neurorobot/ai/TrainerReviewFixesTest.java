package ua.nure.neurorobot.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.worlds.sdk.Observation;
import ua.nure.neurorobot.worlds.sdk.StrategyProfile;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;

/** Rows U01 to U06 of feature 11: the review fixes of the trainer, the codec and the input extension. */
class TrainerReviewFixesTest {

    private final GridWorldFixture world = new GridWorldFixture();
    private final DqnTrainer trainer = new DqnTrainer();
    private final DenseModelFactory factory = new DenseModelFactory();

    /** Listener that counts every call. */
    private static final class Counting implements TrainingListener {
        int episodes;
        int checkpoints;

        @Override
        public void onEpisode(EpisodeSummary summary) {
            episodes++;
        }

        @Override
        public void onCheckpoint(TrainingCheckpoint checkpoint) {
            checkpoints++;
        }
    }

    private TrainingCheckpoint pausedAfter(int episodes, ModelSnapshot model, StrategyProfile strategy, TrainingConfig config) {
        Counting counting = new Counting();
        return trainer.train(world, 1, model, strategy, config, 5L, null, counting, () -> counting.episodes >= episodes);
    }

    @Test
    @DisplayName("U01 resume rejects a parameter outside the clip and a completedEpisodes outside 0..episodes before any episode")
    void U01_resume_rejectsCorruptedCheckpoint() {
        // red when validateRanges or the completedEpisodes check is removed from the resume branch
        StrategyProfile strategy = TestConfigs.profile(TrainingStrategy.EXPLORER);
        TrainingConfig config = TestConfigs.config(1, strategy, 12);
        ModelSnapshot model = TestConfigs.fresh(TestConfigs.BASE_KEYS, List.of(), 2);
        TrainingCheckpoint good = pausedAfter(3, model, strategy, config);

        double[] widened = good.parameters().weights().get(0).values().clone();
        widened[0] = 7.5;
        ParameterTensor first = good.parameters().weights().get(0);
        List<ParameterTensor> tensors = new ArrayList<>(good.parameters().weights());
        tensors.set(0, new ParameterTensor(first.rows(), first.cols(), widened));
        ModelParameters outOfRange = new ModelParameters(good.parameters().schemaVersion(), tensors, good.parameters().biases());
        TrainingCheckpoint tooBig = new TrainingCheckpoint(
                good.architecture(), outOfRange, good.trainerState(), good.completedEpisodes(), good.prngState());
        TrainingCheckpoint tooMany = new TrainingCheckpoint(
                good.architecture(), good.parameters(), good.trainerState(), config.episodes() + 1, good.prngState());
        TrainingCheckpoint negative = new TrainingCheckpoint(
                good.architecture(), good.parameters(), good.trainerState(), -1, good.prngState());

        for (TrainingCheckpoint bad : List.of(tooBig, tooMany, negative)) {
            Counting counting = new Counting();
            assertThatThrownBy(() -> trainer.train(world, 1, model, strategy, config, 5L, bad, counting, () -> false))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThat(counting.episodes).isZero();
            assertThat(counting.checkpoints).isZero();
        }
    }

    @Test
    @DisplayName("U02 decode rejects a negative stepCount and a NaN reward or feature in a replay slot")
    void U02_decode_rejectsNegativeStepCountAndNonFiniteNumbers() {
        // red when the finite check is dropped from number()/doubles() or the stepCount check is removed
        ModelArchitecture arch = factory.architecture(TestConfigs.BASE_KEYS, TestConfigs.ACTION_KEYS, List.of(2));
        NetworkParams target = NetworkParams.of(arch, factory.initialise(arch, 77, 0.5));
        double[] clean = {0.0, 1.0, 0.0, 1.0};

        assertThatThrownBy(() -> TrainerStateCodec.decode(TrainerStateCodec.encode(target, new ReplayBuffer(3), -1L), arch))
                .isInstanceOf(IllegalArgumentException.class);

        ReplayBuffer nanReward = new ReplayBuffer(3);
        nanReward.add(new Transition(clean, 0, Double.NaN, clean, false));
        assertThatThrownBy(() -> TrainerStateCodec.decode(TrainerStateCodec.encode(target, nanReward, 1L), arch))
                .isInstanceOf(IllegalArgumentException.class);

        ReplayBuffer nanFeature = new ReplayBuffer(3);
        nanFeature.add(new Transition(new double[] {0.0, Double.NaN, 0.0, 1.0}, 0, 0.5, clean, false));
        assertThatThrownBy(() -> TrainerStateCodec.decode(TrainerStateCodec.encode(target, nanFeature, 1L), arch))
                .isInstanceOf(IllegalArgumentException.class);

        ReplayBuffer fine = new ReplayBuffer(3);
        fine.add(new Transition(clean, 1, 0.5, clean, true));
        assertThat(TrainerStateCodec.decode(TrainerStateCodec.encode(target, fine, 0L), arch).stepCount()).isZero();
    }

    @Test
    @DisplayName("U03 a model lacking one manifest action fails with IAE before any listener call")
    void U03_train_modelWithoutAManifestAction_failsBeforeTheFirstEpisode() {
        // red when the manifest-action loop is removed from checkKeys: the run would start with two outputs
        StrategyProfile strategy = TestConfigs.profile(TrainingStrategy.EXPLORER);
        ModelArchitecture twoActions = factory.architecture(TestConfigs.BASE_KEYS, List.of("MOVE_FORWARD", "MOVE_LEFT"), List.of());
        ModelSnapshot model = TestConfigs.snapshot(twoActions, factory.initialise(twoActions, 3, 0.5));
        Counting counting = new Counting();

        assertThatThrownBy(() -> trainer.train(world, 1, model, strategy, TestConfigs.config(1, strategy, 5), 1L, null,
                counting, () -> false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("MOVE_RIGHT");
        assertThat(counting.episodes).isZero();
        assertThat(counting.checkpoints).isZero();
    }

    @Test
    @DisplayName("U04 an episode total that overflows throws ArithmeticException 'non-finite episode reward' and reports no infinite total")
    void U04_train_collisionMultiplier1e308_overflowsTheEpisodeTotal() {
        // red when the finite check on the episode total is removed: an infinite total reaches the listener
        StrategyProfile base = TestConfigs.profile(TrainingStrategy.EXPLORER);
        StrategyProfile huge = new StrategyProfile(TrainingStrategy.EXPLORER, base.title(), base.description(), 1.0, 1.0, 0.0,
                1e308, base.dangerMultiplier(), base.bonusMultiplier());
        List<Double> totals = new ArrayList<>();
        TrainingListener listener = new TrainingListener() {
            @Override
            public void onEpisode(EpisodeSummary summary) {
                totals.add(summary.totalReward());
            }

            @Override
            public void onCheckpoint(TrainingCheckpoint checkpoint) {
            }
        };
        ModelSnapshot model = TestConfigs.fresh(TestConfigs.BASE_KEYS, List.of(), 4);

        assertThatThrownBy(() -> trainer.train(world, 2, model, huge, TestConfigs.config(2, huge, 60), 9L, null, listener,
                () -> false))
                .isInstanceOf(ArithmeticException.class)
                .hasMessage("non-finite episode reward");
        assertThat(totals).allSatisfy(t -> assertThat(t).isFinite());
    }

    @Test
    @DisplayName("U05 extendInputs rejects reordered old keys and a repeated key")
    void U05_extendInputs_rejectsReorderedAndRepeatedKeys() {
        // red when the relative-order check (or the repeated-key check) is removed
        ModelArchitecture from = factory.architecture(TestConfigs.BASE_KEYS, TestConfigs.ACTION_KEYS, List.of(2));
        ModelParameters old = factory.initialise(from, 11, 0.5);

        ModelArchitecture reordered = factory.architecture(
                List.of("goal_ahead", "wall_ahead", "goal_left", "goal_right"), TestConfigs.ACTION_KEYS, List.of(2));
        assertThatThrownBy(() -> factory.extendInputs(from, old, reordered)).isInstanceOf(IllegalArgumentException.class);

        List<String> repeatedKeys = List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right", "goal_right");
        ModelArchitecture five = factory.architecture(
                List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right", "hazard_ahead"), TestConfigs.ACTION_KEYS, List.of(2));
        ModelArchitecture repeated = new ModelArchitecture(five.schemaVersion(), repeatedKeys, five.actionKeys(), five.layers());
        assertThatThrownBy(() -> factory.extendInputs(from, old, repeated)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("U06 a new key between old ones (the model feature's case) is accepted and every Q vector is bitwise unchanged")
    void U06_extendInputs_newKeyBetweenOldOnes_keepsEveryQVectorBitwise() {
        // red when the rule becomes 'old keys first, new keys after': the call throws
        List<String> oldKeys = List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right", "bonus_side");
        List<String> newKeys = List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right", "hazard_ahead", "bonus_side");
        for (List<Integer> hidden : List.of(List.<Integer>of(), List.of(3))) {
            ModelArchitecture from = factory.architecture(oldKeys, TestConfigs.ACTION_KEYS, hidden);
            ModelArchitecture to = factory.architecture(newKeys, TestConfigs.ACTION_KEYS, hidden);
            ModelParameters old = factory.initialise(from, 21, 0.5);

            ModelParameters extended = factory.extendInputs(from, old, to);

            DenseNetwork network = new DenseNetwork();
            ModelSnapshot oldModel = TestConfigs.snapshot(from, old);
            ModelSnapshot newModel = TestConfigs.snapshot(to, extended);
            SeededRandom rng = new SeededRandom(5);
            for (int i = 0; i < 25; i++) {
                double[] full = new double[6];
                for (int j = 0; j < 6; j++) {
                    full[j] = rng.nextDouble() * 4 - 2;
                }
                double[] qOld = network.predictQ(oldModel, new Observation(newKeys, full).select(oldKeys));
                double[] qNew = network.predictQ(newModel, full);
                for (int a = 0; a < 3; a++) {
                    assertThat(qNew[a] == qOld[a]).as("hidden " + hidden + " input " + i + " output " + a).isTrue();
                }
            }
        }
    }
}
