package ua.nure.neurorobot.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import ua.nure.neurorobot.worlds.sdk.StrategyProfile;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;

/** Shared builders of the ai tests: trainer configs, strategies, keys and the reference models of contract 10. */
final class TestConfigs {

    static final List<String> BASE_KEYS = List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right");
    static final List<String> ACTION_KEYS = List.of("MOVE_FORWARD", "MOVE_LEFT", "MOVE_RIGHT");

    private TestConfigs() {}

    /** Strategy profile of the fixture's manifest. */
    static StrategyProfile profile(TrainingStrategy strategy) {
        for (StrategyProfile p : new GridWorldFixture().manifest().strategies()) {
            if (p.strategy() == strategy) {
                return p;
            }
        }
        throw new IllegalArgumentException(strategy.name());
    }

    /** Contract 11 values; the tick limit of the level is the step limit; a proof never ends by time. */
    static TrainingConfig config(int stage, StrategyProfile strategy, int episodes) {
        return new TrainingConfig(
                episodes, stage == 1 ? 30 : 50, 0.05, 0.9, strategy.epsilonStart(), strategy.epsilonEnd(),
                strategy.epsilonDecayFraction(), 2000, 16, 50, 32, 1.0, 1.0, 2, 10, 600_000L);
    }

    /** True when every tensor and bias vector of both parameter sets is bitwise equal. */
    static boolean sameParameters(ModelParameters a, ModelParameters b) {
        if (a.schemaVersion() != b.schemaVersion() || a.weights().size() != b.weights().size()
                || a.biases().size() != b.biases().size()) {
            return false;
        }
        for (int k = 0; k < a.weights().size(); k++) {
            ParameterTensor x = a.weights().get(k);
            ParameterTensor y = b.weights().get(k);
            if (x.rows() != y.rows() || x.cols() != y.cols() || !java.util.Arrays.equals(x.values(), y.values())
                    || !java.util.Arrays.equals(a.biases().get(k), b.biases().get(k))) {
                return false;
            }
        }
        return true;
    }

    static ModelSnapshot snapshot(ModelArchitecture architecture, ModelParameters parameters) {
        return new ModelSnapshot(UUID.randomUUID(), 1, null, architecture, parameters, "");
    }

    static ModelArchitecture architecture(List<String> observationKeys, List<Integer> hidden) {
        return new DenseModelFactory().architecture(observationKeys, ACTION_KEYS, hidden);
    }

    /** Fresh model of the proofs: factory architecture, seeded weights in [-0.5, 0.5]. */
    static ModelSnapshot fresh(List<String> observationKeys, List<Integer> hidden, long seed) {
        DenseModelFactory factory = new DenseModelFactory();
        ModelArchitecture arch = factory.architecture(observationKeys, ACTION_KEYS, hidden);
        return snapshot(arch, factory.initialise(arch, seed, 0.5));
    }

    static ModelParameters params(double[][] weightRows, int[] cols, double[][] biases) {
        List<ParameterTensor> tensors = new ArrayList<>();
        List<double[]> bs = new ArrayList<>();
        for (int k = 0; k < weightRows.length; k++) {
            tensors.add(new ParameterTensor(biases[k].length, cols[k], weightRows[k].clone()));
            bs.add(biases[k].clone());
        }
        return new ModelParameters(1, List.copyOf(tensors), List.copyOf(bs));
    }

    /** Contract 10 reference model without hidden layer, inputs wall_ahead, goal_ahead, goal_left, goal_right. */
    static ModelSnapshot referenceDirect() {
        ModelArchitecture arch = architecture(BASE_KEYS, List.of());
        double[] w = {-1.0, 0.5, 0, 0, 0, 0, 0.3, 0, 0, 0, 0, 0.3};
        return snapshot(arch, params(new double[][] {w}, new int[] {4}, new double[][] {{0, 0.05, 0}}));
    }

    /** Contract 10 reference model with two hidden neurons. */
    static ModelSnapshot referenceHidden2() {
        ModelArchitecture arch = architecture(BASE_KEYS, List.of(2));
        double[] w0 = {-1, 1, 0, 0, 0, 0, 1, -1};
        double[] w1 = {1, 0, 0, 0.5, 0, -0.5};
        return snapshot(arch, params(new double[][] {w0, w1}, new int[] {4, 2}, new double[][] {{0, 0}, {0, 0.05, 0}}));
    }

    /** Reference direct model with the input hazard_ahead at weight -1.0 to MOVE_FORWARD (inserted before bonus_side). */
    static ModelSnapshot referenceDirectHazard() {
        List<String> keys = List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right", "hazard_ahead");
        ModelArchitecture arch = architecture(keys, List.of());
        double[] w = {-1.0, 0.5, 0, 0, -1.0, 0, 0, 0.3, 0, 0, 0, 0, 0, 0.3, 0};
        return snapshot(arch, params(new double[][] {w}, new int[] {5}, new double[][] {{0, 0.05, 0}}));
    }
}
