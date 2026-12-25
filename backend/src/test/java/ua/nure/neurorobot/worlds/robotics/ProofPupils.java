package ua.nure.neurorobot.worlds.robotics;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ua.nure.neurorobot.ai.DenseModelFactory;
import ua.nure.neurorobot.ai.DenseNetwork;
import ua.nure.neurorobot.ai.DqnTrainer;
import ua.nure.neurorobot.ai.EpisodeSummary;
import ua.nure.neurorobot.ai.ModelArchitecture;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.ai.TrainingCheckpoint;
import ua.nure.neurorobot.ai.TrainingConfig;
import ua.nure.neurorobot.ai.TrainingListener;
import ua.nure.neurorobot.worlds.sdk.EnvironmentState;
import ua.nure.neurorobot.worlds.sdk.RunMode;
import ua.nure.neurorobot.worlds.sdk.StepResult;
import ua.nure.neurorobot.worlds.sdk.StrategyProfile;
import ua.nure.neurorobot.worlds.sdk.TrainingDefaults;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/**
 * The twenty pupils of the numeric proofs of levels 3 to 5: a direct model with both sensors that learns level by level
 * with the real trainer on the real world. The pupils arriving at each level are trained once and cached.
 */
final class ProofPupils {

    private static final List<String> BASE_KEYS = List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right");
    private static final List<String> ALL_KEYS =
            List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right", "hazard_ahead", "bonus_side");
    private static final List<String> ACTION_KEYS = List.of("MOVE_FORWARD", "MOVE_LEFT", "MOVE_RIGHT");
    private static final int FIRST_PUPIL = 101;
    private static final int PUPILS = 20;

    private static final RoboticsWorld WORLD = new RoboticsWorld();
    private static final Map<Integer, List<ModelSnapshot>> ARRIVING = new HashMap<>();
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

    private ProofPupils() {}

    /** How many of the pupils, as they arrive at the level, reach the finish in a greedy scored run. */
    static int arrivingGoals(int level) {
        return goals(arriving(level), level);
    }

    /** How many of the pupils reach the finish after one pack of the level with the given strategy. */
    static int goalsAfterPack(int level, TrainingStrategy strategy, int episodes) {
        List<ModelSnapshot> pupils = arriving(level);
        List<ModelSnapshot> trained = new ArrayList<>();
        for (int i = 0; i < pupils.size(); i++) {
            trained.add(train(pupils.get(i), level, strategy, episodes, 50000L * level + FIRST_PUPIL + i));
        }
        return goals(trained, level);
    }

    private static List<ModelSnapshot> arriving(int level) {
        List<ModelSnapshot> cached = ARRIVING.get(level);
        if (cached != null) {
            return cached;
        }
        List<ModelSnapshot> pupils = new ArrayList<>();
        for (int i = 0; i < PUPILS; i++) {
            int seed = FIRST_PUPIL + i;
            if (level == 3) {
                pupils.add(afterLevelTwo(seed));
            } else {
                ModelSnapshot model = arriving(level - 1).get(i);
                for (int j = 0; j < 2; j++) {
                    model = train(model, level - 1, TrainingStrategy.EXPLORER, 60, 10000L * (level - 1) + 1000 * j + seed);
                }
                pupils.add(model);
            }
        }
        ARRIVING.put(level, pupils);
        return pupils;
    }

    /** A fresh model trained on level 1, given both sensors, then trained on level 2. */
    private static ModelSnapshot afterLevelTwo(int seed) {
        DenseModelFactory factory = new DenseModelFactory();
        ModelArchitecture direct = factory.architecture(BASE_KEYS, ACTION_KEYS, List.of());
        ModelSnapshot fresh = snapshot(direct, factory.initialise(direct, seed, 0.5));
        ModelSnapshot onLevelOne = train(fresh, 1, TrainingStrategy.EXPLORER, 30, 1000 + seed);
        ModelArchitecture wider = factory.architecture(ALL_KEYS, ACTION_KEYS, List.of());
        ModelSnapshot withSensors = snapshot(wider,
                factory.extendInputs(onLevelOne.architecture(), onLevelOne.parameters(), wider));
        return train(withSensors, 2, TrainingStrategy.EXPLORER, 60, 2000 + seed);
    }

    private static ModelSnapshot snapshot(ModelArchitecture architecture, ModelParameters parameters) {
        return new ModelSnapshot(UUID.randomUUID(), 1, null, architecture, parameters, "");
    }

    private static StrategyProfile profile(TrainingStrategy strategy) {
        for (StrategyProfile p : WORLD.manifest().strategies()) {
            if (p.strategy() == strategy) {
                return p;
            }
        }
        throw new IllegalArgumentException(strategy.name());
    }

    /** One training pack with a fresh buffer and target; the configuration is the manifest's; no time limit applies. */
    private static ModelSnapshot train(ModelSnapshot model, int stage, TrainingStrategy strategy, int episodes, long seed) {
        WorldManifest manifest = WORLD.manifest();
        TrainingDefaults d = manifest.trainingDefaults();
        StrategyProfile p = profile(strategy);
        TrainingConfig config = new TrainingConfig(episodes, manifest.levels().get(stage - 1).tickLimit(),
                d.learningRate(), d.gamma(), p.epsilonStart(), p.epsilonEnd(), p.epsilonDecayFraction(),
                d.replayCapacity(), d.batchSize(), d.targetSyncEvery(), d.learnStartTransitions(), d.huberDelta(),
                d.parameterClip(), d.randomStartEvery(), manifest.trainingLimits().checkpointEveryEpisodes(), 600_000L);
        TrainingCheckpoint checkpoint =
                new DqnTrainer().train(WORLD, stage, model, p, config, seed, null, SILENT, () -> false);
        if (checkpoint.completedEpisodes() != episodes) {
            throw new IllegalStateException("training stopped after " + checkpoint.completedEpisodes() + " episodes");
        }
        return snapshot(checkpoint.architecture(), checkpoint.parameters());
    }

    private static int goals(List<ModelSnapshot> models, int level) {
        DenseNetwork network = new DenseNetwork();
        int goals = 0;
        for (ModelSnapshot model : models) {
            long seed = WORLD.createChallengeSeed(0, level, 1);
            EnvironmentState state = WORLD.initialState(seed, level, RunMode.SCORED);
            StepResult last = null;
            while (!state.ended()) {
                double[] x = WORLD.observe(state).select(model.architecture().observationKeys());
                int choice = network.chooseAction(network.predictQ(model, x), model.architecture().actionKeys(),
                        WORLD.availableActions(state));
                last = WORLD.step(state, model.architecture().actionKeys().get(choice));
                state = last.nextState();
            }
            goals += last.success() ? 1 : 0;
        }
        return goals;
    }
}
