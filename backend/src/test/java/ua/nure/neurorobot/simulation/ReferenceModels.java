package ua.nure.neurorobot.simulation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import ua.nure.neurorobot.ai.Activation;
import ua.nure.neurorobot.ai.DenseModelValidator;
import ua.nure.neurorobot.ai.LayerKind;
import ua.nure.neurorobot.ai.LayerSpec;
import ua.nure.neurorobot.ai.ModelArchitecture;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.ai.ParameterTensor;

/**
 * The reference models of robotics-world section 10 (REF, TURN, BOTH, FWD) as plain {@code ai} records, shared by the
 * unit tests and the integration tests of feature 10. Direct models: INPUT then OUTPUT, LINEAR, no hidden layer.
 */
public final class ReferenceModels {

    /** The actions of the robotics world, in manifest order. */
    public static final List<String> ACTIONS = List.of("MOVE_FORWARD", "MOVE_LEFT", "MOVE_RIGHT");

    /** The four base observation keys. */
    public static final List<String> BASE = List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right");

    private ReferenceModels() {
    }

    /** Architecture and parameters of one model. */
    public record Built(ModelArchitecture architecture, ModelParameters parameters) {

        /** The model as the engine sees it, with a fresh id and the real hash. */
        public ModelSnapshot snapshot() {
            return new ModelSnapshot(UUID.randomUUID(), 1, null, architecture, parameters, hash());
        }

        /** Hex SHA-256 of the parameters, from the real validator. */
        public String hash() {
            return new DenseModelValidator().computeHash(parameters);
        }
    }

    private static ModelArchitecture architecture(List<String> keys) {
        return new ModelArchitecture(1, List.copyOf(keys), ACTIONS, List.of(
                new LayerSpec(LayerKind.INPUT, keys.size(), Activation.LINEAR),
                new LayerSpec(LayerKind.OUTPUT, ACTIONS.size(), Activation.LINEAR)));
    }

    private static ModelParameters parameters(double[][] rows, double[] biases) {
        int cols = rows[0].length;
        double[] flat = new double[rows.length * cols];
        for (int to = 0; to < rows.length; to++) {
            System.arraycopy(rows[to], 0, flat, to * cols, cols);
        }
        return new ModelParameters(1, List.of(new ParameterTensor(rows.length, cols, flat)), List.of(biases));
    }

    /** The reference direct model; the sensor columns are present when the flags say so. */
    public static Built direct(double turn, boolean hazardSensor, boolean bonusSensor) {
        List<String> keys = new ArrayList<>(BASE);
        if (hazardSensor) {
            keys.add("hazard_ahead");
        }
        if (bonusSensor) {
            keys.add("bonus_side");
        }
        double[][] w = new double[3][keys.size()];
        w[0][0] = -1.0;
        w[0][1] = 0.5;
        w[1][2] = turn;
        w[2][3] = turn;
        if (hazardSensor) {
            w[0][keys.indexOf("hazard_ahead")] = -1.0;
        }
        if (bonusSensor) {
            w[1][keys.indexOf("bonus_side")] = -0.6;
            w[2][keys.indexOf("bonus_side")] = 0.6;
        }
        return new Built(architecture(keys), parameters(w, new double[] {0.0, 0.05, 0.0}));
    }

    /** REF: level 1 in 9 ticks (100), level 2 in 13 ticks with 2 hazards (94). */
    public static Built ref() {
        return direct(0.3, false, false);
    }

    /** TURN: goal side weights 0.7; level 2 in 15 ticks with 2 collisions (81.333). */
    public static Built turn() {
        return direct(0.7, false, false);
    }

    /** BOTH: both bought sensors; level 2 in 13 ticks, bonus b2 collected, 100. */
    public static Built both() {
        return direct(0.3, true, true);
    }

    /**
     * REF plus the bonus sensor with zero weights: the same run as REF, but the model reads 5 keys (the base four and
     * {@code bonus_side}, without {@code hazard_ahead}), so its key order differs from the manifest order of 6 keys.
     */
    public static Built refWithBonusSensor() {
        List<String> keys = new ArrayList<>(BASE);
        keys.add("bonus_side");
        double[][] w = new double[3][keys.size()];
        w[0][0] = -1.0;
        w[0][1] = 0.5;
        w[1][2] = 0.3;
        w[2][3] = 0.3;
        return new Built(architecture(keys), parameters(w, new double[] {0.0, 0.05, 0.0}));
    }

    /** FWD: all weights 0 and bias 0.1 on MOVE_FORWARD; level 1 ends in a LOOP after 6 ticks. */
    public static Built fwd() {
        return new Built(architecture(BASE), parameters(new double[3][BASE.size()], new double[] {0.1, 0.0, 0.0}));
    }

    /** LEFT: all weights 0 and bias 0.1 on MOVE_LEFT; level 1 ends in a LOOP after 6 ticks with 1 collision and 2 revisits. */
    public static Built left() {
        return new Built(architecture(BASE), parameters(new double[3][BASE.size()], new double[] {0.0, 0.1, 0.0}));
    }
}
