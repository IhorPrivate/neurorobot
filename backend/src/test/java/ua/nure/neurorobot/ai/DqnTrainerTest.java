package ua.nure.neurorobot.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import ua.nure.neurorobot.worlds.sdk.StepResult;
import ua.nure.neurorobot.worlds.sdk.StrategyProfile;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;

class DqnTrainerTest {

    private static final BooleanSupplier NEVER = () -> false;

    private final GridWorldFixture world = new GridWorldFixture();
    private final DqnTrainer trainer = new DqnTrainer();

    /** Listener that keeps everything it is told. */
    private static final class Collector implements TrainingListener {
        final List<EpisodeSummary> episodes = new ArrayList<>();
        final List<TrainingCheckpoint> checkpoints = new ArrayList<>();

        @Override
        public void onEpisode(EpisodeSummary summary) {
            episodes.add(summary);
        }

        @Override
        public void onCheckpoint(TrainingCheckpoint checkpoint) {
            checkpoints.add(checkpoint);
        }
    }

    /** Mutable copy of a training config, so a test changes one field. */
    private static final class Cfg {
        int episodes;
        int maxSteps;
        double learningRate;
        double gamma;
        double epsilonStart;
        double epsilonEnd;
        double decay;
        int capacity;
        int batch;
        int sync;
        int learnStart;
        double delta;
        double clip;
        int randomStart;
        int checkpointEvery;
        long timeLimit;

        static Cfg of(TrainingConfig c) {
            Cfg f = new Cfg();
            f.episodes = c.episodes();
            f.maxSteps = c.maxStepsPerEpisode();
            f.learningRate = c.learningRate();
            f.gamma = c.gamma();
            f.epsilonStart = c.epsilonStart();
            f.epsilonEnd = c.epsilonEnd();
            f.decay = c.epsilonDecayFraction();
            f.capacity = c.replayCapacity();
            f.batch = c.batchSize();
            f.sync = c.targetSyncEvery();
            f.learnStart = c.learnStartTransitions();
            f.delta = c.huberDelta();
            f.clip = c.parameterClip();
            f.randomStart = c.randomStartEvery();
            f.checkpointEvery = c.checkpointEveryEpisodes();
            f.timeLimit = c.timeLimitMs();
            return f;
        }

        TrainingConfig build() {
            return new TrainingConfig(episodes, maxSteps, learningRate, gamma, epsilonStart, epsilonEnd, decay, capacity,
                    batch, sync, learnStart, delta, clip, randomStart, checkpointEvery, timeLimit);
        }
    }

    private static StrategyProfile explorer() {
        return TestConfigs.profile(TrainingStrategy.EXPLORER);
    }

    private static ModelSnapshot fresh(List<Integer> hidden, long seed) {
        return TestConfigs.fresh(TestConfigs.BASE_KEYS, hidden, seed);
    }

    private TrainingCheckpoint run(
            WorldAdapter w, int stage, ModelSnapshot model, StrategyProfile strategy, TrainingConfig config, long seed,
            TrainingCheckpoint resume, Collector collector, BooleanSupplier stop) {
        return trainer.train(w, stage, model, strategy, config, seed, resume, collector, stop);
    }

    private TrainingCheckpoint run(int stage, ModelSnapshot model, StrategyProfile strategy, int episodes, long seed, Collector c) {
        return run(world, stage, model, strategy, TestConfigs.config(stage, strategy, episodes), seed, null, c, NEVER);
    }

    private static void assertSameCheckpoint(TrainingCheckpoint actual, TrainingCheckpoint expected) {
        assertThat(TestConfigs.sameParameters(actual.parameters(), expected.parameters())).as("parameters").isTrue();
        assertThat(actual.trainerState()).as("trainerState").isEqualTo(expected.trainerState());
        assertThat(actual.prngState()).as("prngState").isEqualTo(expected.prngState());
        assertThat(actual.completedEpisodes()).as("completedEpisodes").isEqualTo(expected.completedEpisodes());
        DenseModelValidator validator = new DenseModelValidator();
        assertThat(validator.computeHash(actual.parameters())).as("hash").isEqualTo(validator.computeHash(expected.parameters()));
    }

    private static TrainingCheckpoint parserCopy(TrainingCheckpoint c) {
        return new TrainingCheckpoint(c.architecture(), c.parameters(), JsonLike.copy(c.trainerState()), c.completedEpisodes(),
                c.prngState());
    }

    private static ReplayBuffer replayOf(TrainingCheckpoint c) {
        return TrainerStateCodec.decode(c.trainerState(), c.architecture()).replay();
    }

    @Test
    void t34_key_isDqnSimple() {
        // goes red when the registry key is another literal
        assertThat(trainer.key()).isEqualTo("dqn-simple");
    }

    @Test
    void t35_listener_episodesInOrderAndCheckpointsEveryFiveAndAtTheEnd() {
        StrategyProfile strategy = explorer();
        Cfg f = Cfg.of(TestConfigs.config(1, strategy, 12));
        f.checkpointEvery = 5;
        TrainingConfig config = f.build();
        Collector c = new Collector();

        TrainingCheckpoint result = run(world, 1, fresh(List.of(), 1), strategy, config, 5, null, c, NEVER);

        assertThat(c.episodes).hasSize(12);
        for (int i = 0; i < 12; i++) {
            EpisodeSummary s = c.episodes.get(i);
            // goes red when episode numbers are 0-based
            assertThat(s.episodeNo()).isEqualTo(i + 1);
            double expectedEpsilon = config.epsilonStart()
                    + (config.epsilonEnd() - config.epsilonStart())
                            * Math.min(1.0, i / Math.max(1.0, config.epsilonDecayFraction() * config.episodes()));
            assertThat(s.epsilon()).isCloseTo(expectedEpsilon, within(1e-12));
            assertThat(s.steps()).isBetween(1, config.maxStepsPerEpisode());
        }
        assertThat(c.episodes.get(0).epsilon()).isEqualTo(1.0);
        assertThat(c.checkpoints).extracting(TrainingCheckpoint::completedEpisodes).containsExactly(5, 10, 12);
        assertThat(result.completedEpisodes()).isEqualTo(12);
        assertThat(result.prngState()).isEqualTo(c.checkpoints.get(2).prngState());
    }

    @Test
    void t36_everyCheckpoint_hasFiniteParametersInsideTheClip() {
        int checkpoints = 0;
        for (long seed = 1; seed <= 5; seed++) {
            for (TrainingStrategy strategy : TrainingStrategy.values()) {
                for (List<Integer> hidden : List.of(List.<Integer>of(), List.of(3))) {
                    // multipliers x100 stress the stability: without the clamp the targets pull weights far beyond 1
                    StrategyProfile base = TestConfigs.profile(strategy);
                    StrategyProfile profile = new StrategyProfile(strategy, base.title(), base.description(),
                            base.epsilonStart(), base.epsilonEnd(), base.epsilonDecayFraction(),
                            base.collisionMultiplier() * 100, base.dangerMultiplier() * 100, base.bonusMultiplier() * 100);
                    Cfg f = Cfg.of(TestConfigs.config(2, profile, 20));
                    f.checkpointEvery = 5;
                    Collector c = new Collector();

                    run(world, 2, fresh(hidden, seed), profile, f.build(), 1000 + seed, null, c, NEVER);

                    for (TrainingCheckpoint cp : c.checkpoints) {
                        checkpoints++;
                        for (ParameterTensor t : cp.parameters().weights()) {
                            for (double v : t.values()) {
                                // goes red when the clamp is removed from apply: some weight leaves [-1, 1]
                                assertThat(v).as(strategy + " " + hidden + " seed " + seed).isFinite().isBetween(-1.0, 1.0);
                            }
                        }
                        for (double[] bias : cp.parameters().biases()) {
                            for (double v : bias) {
                                assertThat(v).as(strategy + " " + hidden + " seed " + seed).isFinite().isBetween(-1.0, 1.0);
                            }
                        }
                    }
                }
            }
        }
        assertThat(checkpoints).isEqualTo(5 * 3 * 2 * 4);
    }

    @Test
    void t37_sameArgumentsTwiceInOneJvm_giveBitwiseEqualCheckpoints() {
        StrategyProfile strategy = TestConfigs.profile(TrainingStrategy.CAUTIOUS);
        TrainingConfig config = TestConfigs.config(2, strategy, 25);
        Collector first = new Collector();
        Collector second = new Collector();

        run(world, 2, fresh(List.of(3), 4), strategy, config, 77, null, first, NEVER);
        // goes red when the generator is seeded from System.nanoTime(): the second run differs
        run(world, 2, fresh(List.of(3), 4), strategy, config, 77, null, second, NEVER);

        assertThat(first.checkpoints).hasSize(3);
        assertThat(second.checkpoints).hasSize(3);
        for (int i = 0; i < 3; i++) {
            assertSameCheckpoint(second.checkpoints.get(i), first.checkpoints.get(i));
        }
    }

    @Test
    void t38_differentSeeds_giveDifferentParameters() {
        StrategyProfile strategy = explorer();
        // goes red when the seed argument is ignored
        TrainingCheckpoint a = run(1, fresh(List.of(), 3), strategy, 10, 7, new Collector());
        TrainingCheckpoint b = run(1, fresh(List.of(), 3), strategy, 10, 8, new Collector());

        assertThat(TestConfigs.sameParameters(a.parameters(), b.parameters())).isFalse();
        assertThat(a.prngState()).isNotEqualTo(b.prngState());
    }

    @Test
    void t39_stopAndResumeThroughJson_equalsAnUninterruptedRun() {
        StrategyProfile strategy = TestConfigs.profile(TrainingStrategy.CAUTIOUS);
        TrainingConfig config = TestConfigs.config(2, strategy, 20);
        ModelSnapshot model = fresh(List.of(3), 9);
        Collector straight = new Collector();
        TrainingCheckpoint whole = run(world, 2, model, strategy, config, 31, null, straight, NEVER);

        Collector firstPart = new Collector();
        TrainingCheckpoint paused = run(world, 2, model, strategy, config, 31, null, firstPart,
                () -> firstPart.episodes.size() >= 7);
        assertThat(paused.completedEpisodes()).isEqualTo(7);
        Collector secondPart = new Collector();
        // goes red when the generator is seeded from the seed again on resume instead of restored
        TrainingCheckpoint resumed = run(world, 2, model, strategy, config, 31, parserCopy(paused), secondPart, NEVER);

        assertThat(resumed.completedEpisodes()).isEqualTo(20);
        assertThat(secondPart.episodes).hasSize(13);
        assertThat(secondPart.episodes.get(0).episodeNo()).isEqualTo(8);
        assertSameCheckpoint(resumed, whole);
    }

    @Test
    void t40_stopRequestedFromTheStart_runsExactlyOneEpisode() {
        Collector c = new Collector();
        StrategyProfile strategy = explorer();

        // goes red when the stop flag is polled before the episode instead of after it
        TrainingCheckpoint result =
                run(world, 1, fresh(List.of(), 1), strategy, TestConfigs.config(1, strategy, 10), 3, null, c, () -> true);

        assertThat(c.episodes).hasSize(1);
        assertThat(c.checkpoints).hasSize(1);
        assertThat(result.completedEpisodes()).isEqualTo(1);
        assertThat(c.checkpoints.get(0).completedEpisodes()).isEqualTo(1);
    }

    @Test
    void t41_timeLimit_stopsAfterTheEpisodeThatUsedItUp() {
        AtomicLong calls = new AtomicLong();
        LongSupplier clock = () -> calls.getAndIncrement() * 10_000_000L;
        DqnTrainer timed = new DqnTrainer(clock);
        StrategyProfile strategy = explorer();
        Cfg f = Cfg.of(TestConfigs.config(1, strategy, 20));
        f.timeLimit = 25;
        Collector c = new Collector();

        // the clock reads 0 at the start and then 10, 20, 30 ms after the episodes: the third one passes 25 ms
        // goes red when the time check is removed: all 20 episodes would run
        TrainingCheckpoint result = timed.train(world, 1, fresh(List.of(), 1), strategy, f.build(), 3, null, c, NEVER);

        assertThat(c.episodes).hasSize(3);
        assertThat(result.completedEpisodes()).isEqualTo(3);
        assertThat(c.checkpoints).hasSize(1);
        assertThat(c.checkpoints.get(0).completedEpisodes()).isEqualTo(3);
    }

    @Test
    void t42_resume_ignoresTheModelArgument() {
        StrategyProfile strategy = explorer();
        TrainingConfig config = TestConfigs.config(1, strategy, 12);
        ModelSnapshot model = fresh(List.of(), 2);
        Collector firstPart = new Collector();
        TrainingCheckpoint paused = run(world, 1, model, strategy, config, 5, null, firstPart,
                () -> firstPart.episodes.size() >= 4);

        TrainingCheckpoint withOwnModel = run(world, 1, model, strategy, config, 5, parserCopy(paused), new Collector(), NEVER);
        // goes red when model.parameters() is used on resume instead of the checkpoint
        TrainingCheckpoint withOtherModel =
                run(world, 1, fresh(List.of(3), 99), strategy, config, 5, parserCopy(paused), new Collector(), NEVER);

        assertThat(withOwnModel.completedEpisodes()).isEqualTo(12);
        assertSameCheckpoint(withOtherModel, withOwnModel);
    }

    @Test
    void t43_strategiesChangeTrainingAndTheRewardUsesTheStrategy() {
        StrategyProfile exp = TestConfigs.profile(TrainingStrategy.EXPLORER);
        StrategyProfile cau = TestConfigs.profile(TrainingStrategy.CAUTIOUS);
        StrategyProfile see = TestConfigs.profile(TrainingStrategy.REWARD_SEEKER);
        ModelSnapshot model = fresh(List.of(), 6);

        TrainingCheckpoint a = run(2, model, exp, 20, 11, new Collector());
        TrainingCheckpoint b = run(2, model, cau, 20, 11, new Collector());
        TrainingCheckpoint c = run(2, model, see, 20, 11, new Collector());
        assertThat(TestConfigs.sameParameters(a.parameters(), b.parameters())).isFalse();
        assertThat(TestConfigs.sameParameters(a.parameters(), c.parameters())).isFalse();
        assertThat(TestConfigs.sameParameters(b.parameters(), c.parameters())).isFalse();

        double[] collisionReward = new double[2];
        StrategyProfile[] profiles = {exp, cau};
        for (int i = 0; i < 2; i++) {
            RecordingWorld recording = new RecordingWorld(world);
            TrainingCheckpoint cp = run(recording, 2, model, profiles[i], TestConfigs.config(2, profiles[i], 10), 11, null,
                    new Collector(), NEVER);
            ReplayBuffer replay = replayOf(cp);
            assertThat(recording.steps.size()).isEqualTo(replay.size());
            int seen = 0;
            for (int s = 0; s < recording.steps.size(); s++) {
                if (recording.steps.get(s).outcomes().equals(List.of("COLLISION", "STEP"))) {
                    seen++;
                    collisionReward[i] = replay.get(s).reward();
                    // goes red when neutralReward is stored instead of reward(outcomes, strategy)
                    assertThat(replay.get(s).reward()).as(profiles[i].strategy() + " step " + s)
                            .isCloseTo(i == 0 ? -0.32 : -0.62, within(1e-12));
                }
            }
            assertThat(seen).as("collision steps under " + profiles[i].strategy()).isPositive();
        }
        assertThat(collisionReward[0]).isNotEqualTo(collisionReward[1]);

        StrategyProfile tripleBonus = new StrategyProfile(TrainingStrategy.REWARD_SEEKER, "Bonus x3", "test", 1.0, 1.0, 0.5,
                1.0, 1.0, 3.0);
        RecordingWorld recording = new RecordingWorld(world);
        TrainingCheckpoint cp = run(recording, 2, model, tripleBonus, TestConfigs.config(2, tripleBonus, 40), 11, null,
                new Collector(), NEVER);
        ReplayBuffer replay = replayOf(cp);
        int bonusSteps = 0;
        for (int s = 0; s < recording.steps.size(); s++) {
            StepResult step = recording.steps.get(s);
            if (step.outcomes().contains("BONUS")) {
                bonusSteps++;
                double expected = world.manifest().rewardPolicy().reward(step.outcomes(), tripleBonus);
                assertThat(replay.get(s).reward()).isCloseTo(expected, within(1e-12));
                assertThat(replay.get(s).reward()).isNotCloseTo(step.reward(), within(0.1));
            }
        }
        assertThat(bonusSteps).as("bonus steps").isPositive();
    }

    @Test
    void t44_randomStartEvery_decidesWhichEpisodesStartAtRandom() {
        StrategyProfile strategy = explorer();
        RecordingWorld everyOther = new RecordingWorld(world);
        run(everyOther, 1, fresh(List.of(), 1), strategy, TestConfigs.config(1, strategy, 8), 4, null, new Collector(), NEVER);

        assertThat(everyOther.initialSeeds).hasSize(8);
        for (int e = 0; e < 8; e++) {
            // goes red when every episode starts at random: the even indexes would carry a seed
            if (e % 2 == 0) {
                assertThat(everyOther.initialSeeds.get(e)).as("episode " + e).isZero();
            } else {
                assertThat(everyOther.initialSeeds.get(e)).as("episode " + e).isNotZero();
            }
        }

        Cfg f = Cfg.of(TestConfigs.config(1, strategy, 6));
        f.randomStart = 0;
        RecordingWorld never = new RecordingWorld(world);
        run(never, 1, fresh(List.of(), 1), strategy, f.build(), 4, null, new Collector(), NEVER);
        assertThat(never.initialSeeds).hasSize(6).containsOnly(0L);
    }

    @Test
    void t45_goalIsTerminalAndTickLimitIsACutOff() {
        StrategyProfile strategy = explorer();
        RecordingWorld recording = new RecordingWorld(world);

        TrainingCheckpoint cp = run(recording, 1, fresh(List.of(), 1), strategy, TestConfigs.config(1, strategy, 40), 8, null,
                new Collector(), NEVER);

        ReplayBuffer replay = replayOf(cp);
        assertThat(recording.steps).hasSize(replay.size());
        int goals = 0;
        int cutOffs = 0;
        for (int s = 0; s < recording.steps.size(); s++) {
            String reason = recording.steps.get(s).endReason();
            if ("GOAL".equals(reason)) {
                goals++;
                assertThat(replay.get(s).terminal()).as("goal step " + s).isTrue();
            } else if ("TICK_LIMIT".equals(reason)) {
                cutOffs++;
                // goes red when terminal is simply done: a cut-off would then stop bootstrapping
                assertThat(replay.get(s).terminal()).as("tick-limit step " + s).isFalse();
            } else {
                assertThat(replay.get(s).terminal()).as("running step " + s).isFalse();
            }
        }
        assertThat(goals).as("goal steps").isPositive();
        assertThat(cutOffs).as("tick-limit steps").isPositive();
    }

    static Stream<Arguments> invalidConfigs() {
        return Stream.of(
                bad("episodes 0", f -> f.episodes = 0),
                bad("maxSteps 0", f -> f.maxSteps = 0),
                bad("learningRate 0", f -> f.learningRate = 0),
                bad("learningRate NaN", f -> f.learningRate = Double.NaN),
                bad("gamma -0.1", f -> f.gamma = -0.1),
                bad("gamma 1.1", f -> f.gamma = 1.1),
                bad("epsilonStart 1.1", f -> f.epsilonStart = 1.1),
                bad("epsilonEnd -0.1", f -> f.epsilonEnd = -0.1),
                bad("epsilonEnd above start", f -> {
                    f.epsilonStart = 0.4;
                    f.epsilonEnd = 0.5;
                }),
                bad("decay -0.1", f -> f.decay = -0.1),
                bad("decay 1.1", f -> f.decay = 1.1),
                bad("capacity below batch", f -> f.capacity = f.batch - 1),
                bad("batch 0", f -> f.batch = 0),
                bad("sync 0", f -> f.sync = 0),
                bad("learnStart -1", f -> f.learnStart = -1),
                bad("delta 0", f -> f.delta = 0),
                bad("delta NaN", f -> f.delta = Double.NaN),
                bad("clip 0", f -> f.clip = 0),
                bad("clip infinite", f -> f.clip = Double.POSITIVE_INFINITY),
                bad("randomStart -1", f -> f.randomStart = -1),
                bad("checkpointEvery 0", f -> f.checkpointEvery = 0),
                bad("timeLimit 0", f -> f.timeLimit = 0));
    }

    private static Arguments bad(String name, Consumer<Cfg> change) {
        return Arguments.of(name, change);
    }

    @ParameterizedTest(name = "t46 {0}")
    @MethodSource("invalidConfigs")
    void t46_invalidConfigField_throwsBeforeAnyEpisode(String name, Consumer<Cfg> change) {
        StrategyProfile strategy = explorer();
        Cfg f = Cfg.of(TestConfigs.config(1, strategy, 4));
        change.accept(f);
        Collector c = new Collector();
        RecordingWorld recording = new RecordingWorld(world);

        // goes red when the matching check is removed: the config would be accepted and episodes would run
        assertThatThrownBy(() -> run(recording, 1, fresh(List.of(), 1), strategy, f.build(), 1, null, c, NEVER))
                .as(name).isInstanceOf(IllegalArgumentException.class);

        assertThat(c.episodes).isEmpty();
        assertThat(c.checkpoints).isEmpty();
        assertThat(recording.initialSeeds).isEmpty();
    }

    private static ModelSnapshot withWeights(ModelSnapshot base, double firstWeight) {
        List<ParameterTensor> weights = new ArrayList<>(base.parameters().weights());
        double[] values = weights.get(0).values().clone();
        values[0] = firstWeight;
        weights.set(0, new ParameterTensor(weights.get(0).rows(), weights.get(0).cols(), values));
        return TestConfigs.snapshot(base.architecture(),
                new ModelParameters(base.parameters().schemaVersion(), weights, base.parameters().biases()));
    }

    @Test
    void t47_badModel_throwsIllegalArgumentAndLeavesTheListenerAlone() {
        StrategyProfile strategy = explorer();
        TrainingConfig config = TestConfigs.config(1, strategy, 3);
        ModelSnapshot good = fresh(List.of(2), 1);

        List<String> unknownObs = List.of("wall_ahead", "goal_ahead", "goal_left", "radar");
        ModelArchitecture unknownObsArch = TestConfigs.architecture(unknownObs, List.of());
        List<String> unknownActions = List.of("MOVE_FORWARD", "MOVE_LEFT", "TELEPORT");
        ModelArchitecture unknownActionArch = new DenseModelFactory().architecture(TestConfigs.BASE_KEYS, unknownActions, List.of());
        List<ModelSnapshot> models = List.of(
                withWeights(good, 1.5),
                withWeights(good, -1.5),
                withWeights(good, Double.NaN),
                TestConfigs.snapshot(TestConfigs.architecture(TestConfigs.BASE_KEYS, List.of()), good.parameters()),
                TestConfigs.snapshot(unknownObsArch, new DenseModelFactory().initialise(unknownObsArch, 1, 0.5)),
                TestConfigs.snapshot(unknownActionArch, new DenseModelFactory().initialise(unknownActionArch, 1, 0.5)));
        for (int i = 0; i < models.size(); i++) {
            Collector c = new Collector();
            RecordingWorld recording = new RecordingWorld(world);
            ModelSnapshot model = models.get(i);

            // goes red when the range validation is removed: the weight 1.5 would be trained on
            assertThatThrownBy(() -> run(recording, 1, model, strategy, config, 1, null, c, NEVER))
                    .as("model " + i).isInstanceOf(IllegalArgumentException.class);

            assertThat(c.episodes).as("episodes " + i).isEmpty();
            assertThat(c.checkpoints).as("checkpoints " + i).isEmpty();
            assertThat(recording.initialSeeds).as("episodes started " + i).isEmpty();
        }
    }

    @Test
    void t48_nonFiniteUpdate_throwsArithmeticExceptionWithoutAFurtherCheckpoint() {
        StrategyProfile explorer = explorer();
        StrategyProfile huge = new StrategyProfile(TrainingStrategy.EXPLORER, "huge", "test", explorer.epsilonStart(),
                explorer.epsilonEnd(), explorer.epsilonDecayFraction(), 1e308, 1.0, 1.0);
        Cfg f = Cfg.of(TestConfigs.config(1, huge, 6));
        f.learningRate = 1e300;
        f.delta = 1e308;
        f.checkpointEvery = 1;
        Collector c = new Collector();

        // goes red when the exception is caught and the value clamped: the job would finish all 6 episodes
        assertThatThrownBy(() -> run(world, 1, fresh(List.of(), 1), huge, f.build(), 2, null, c, NEVER))
                .isInstanceOf(ArithmeticException.class);

        assertThat(c.episodes.size()).isLessThan(6);
        assertThat(c.checkpoints).hasSameSizeAs(c.episodes);
        for (TrainingCheckpoint cp : c.checkpoints) {
            assertThat(cp.completedEpisodes()).isLessThanOrEqualTo(c.episodes.size());
            for (ParameterTensor t : cp.parameters().weights()) {
                for (double v : t.values()) {
                    assertThat(v).isFinite();
                }
            }
        }
    }

    @Test
    void t49_learnStartAboveAllSteps_leavesTheParametersUnchanged() {
        StrategyProfile strategy = explorer();
        Cfg f = Cfg.of(TestConfigs.config(1, strategy, 5));
        f.learnStart = 100_000;
        ModelSnapshot model = fresh(List.of(2), 4);

        // goes red when the learn-start condition is removed: the first batch would change the weights
        TrainingCheckpoint cp = run(world, 1, model, strategy, f.build(), 6, null, new Collector(), NEVER);

        assertThat(cp.completedEpisodes()).isEqualTo(5);
        assertThat(TestConfigs.sameParameters(cp.parameters(), model.parameters())).isTrue();
        assertThat(((Number) cp.trainerState().get("stepCount")).longValue()).isGreaterThan(5);
    }

    @Test
    void t50_targetSync_copiesTheOnlineNetworkOnTheConfiguredStep() {
        StrategyProfile strategy = explorer();
        ModelSnapshot model = fresh(List.of(2), 4);

        Cfg every = Cfg.of(TestConfigs.config(1, strategy, 6));
        every.sync = 1;
        TrainingCheckpoint synced = run(world, 1, model, strategy, every.build(), 6, null, new Collector(), NEVER);
        NetworkParams syncedTarget = TrainerStateCodec.decode(synced.trainerState(), synced.architecture()).target();
        NetworkParams syncedOnline = NetworkParams.of(synced.architecture(), synced.parameters());
        // goes red when the target is never synchronised: it would stay at the start model
        for (int k = 0; k < syncedOnline.w.length; k++) {
            assertThat(java.util.Arrays.equals(syncedTarget.w[k], syncedOnline.w[k])).as("w " + k).isTrue();
            assertThat(java.util.Arrays.equals(syncedTarget.b[k], syncedOnline.b[k])).as("b " + k).isTrue();
        }
        assertThat(TestConfigs.sameParameters(synced.parameters(), model.parameters())).isFalse();

        Cfg rare = Cfg.of(TestConfigs.config(1, strategy, 6));
        rare.sync = 10_000;
        TrainingCheckpoint kept = run(world, 1, model, strategy, rare.build(), 6, null, new Collector(), NEVER);
        NetworkParams keptTarget = TrainerStateCodec.decode(kept.trainerState(), kept.architecture()).target();
        NetworkParams start = NetworkParams.of(model.architecture(), model.parameters());
        for (int k = 0; k < start.w.length; k++) {
            assertThat(java.util.Arrays.equals(keptTarget.w[k], start.w[k])).as("w " + k).isTrue();
            assertThat(java.util.Arrays.equals(keptTarget.b[k], start.b[k])).as("b " + k).isTrue();
        }
        assertThat(TestConfigs.sameParameters(kept.parameters(), model.parameters())).isFalse();
    }
}
