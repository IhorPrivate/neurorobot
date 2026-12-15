package ua.nure.neurorobot.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.worlds.sdk.Observation;

class DenseModelFactoryTest {

    private final DenseModelFactory factory = new DenseModelFactory();

    private static int count(ModelParameters p) {
        int n = 0;
        for (ParameterTensor t : p.weights()) {
            n += t.values().length;
        }
        return n;
    }

    private static int biasCount(ModelParameters p) {
        int n = 0;
        for (double[] b : p.biases()) {
            n += b.length;
        }
        return n;
    }

    @Test
    void t12_architecture_inputTanhHiddenLinearOutput() {
        ModelArchitecture arch = factory.architecture(TestConfigs.BASE_KEYS, TestConfigs.ACTION_KEYS, List.of(2, 3));

        assertThat(arch.schemaVersion()).isEqualTo(1);
        assertThat(arch.observationKeys()).containsExactlyElementsOf(TestConfigs.BASE_KEYS);
        assertThat(arch.actionKeys()).containsExactlyElementsOf(TestConfigs.ACTION_KEYS);
        // goes red when the hidden activation is LINEAR
        assertThat(arch.layers()).containsExactly(
                new LayerSpec(LayerKind.INPUT, 4, Activation.LINEAR),
                new LayerSpec(LayerKind.DENSE, 2, Activation.TANH),
                new LayerSpec(LayerKind.DENSE, 3, Activation.TANH),
                new LayerSpec(LayerKind.OUTPUT, 3, Activation.LINEAR));

        ModelArchitecture direct = factory.architecture(TestConfigs.BASE_KEYS, TestConfigs.ACTION_KEYS, List.of());
        assertThat(direct.layers()).containsExactly(
                new LayerSpec(LayerKind.INPUT, 4, Activation.LINEAR),
                new LayerSpec(LayerKind.OUTPUT, 3, Activation.LINEAR));
    }

    @Test
    void t13_architecture_rejectsEmptyDuplicateKeysAndEmptyHiddenLayer() {
        List<String> obs = TestConfigs.BASE_KEYS;
        List<String> actions = TestConfigs.ACTION_KEYS;

        assertThatThrownBy(() -> factory.architecture(List.of(), actions, List.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> factory.architecture(obs, List.of(), List.of())).isInstanceOf(IllegalArgumentException.class);
        // goes red when the duplicate-key check is removed
        assertThatThrownBy(() -> factory.architecture(List.of("a", "b", "a"), actions, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> factory.architecture(obs, List.of("x", "x"), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> factory.architecture(obs, actions, List.of(0))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> factory.architecture(obs, actions, List.of(3, -1))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> factory.architecture(obs, actions, Arrays.asList((Integer) null)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void t14_initialise_seededBoundedZeroBiasesAndCounts() {
        ModelArchitecture arch = factory.architecture(TestConfigs.BASE_KEYS, TestConfigs.ACTION_KEYS, List.of(3));

        ModelParameters a = factory.initialise(arch, 7, 0.5);
        ModelParameters b = factory.initialise(arch, 7, 0.5);
        ModelParameters c = factory.initialise(arch, 8, 0.5);
        assertThat(TestConfigs.sameParameters(a, b)).isTrue();
        assertThat(TestConfigs.sameParameters(a, c)).isFalse();
        assertThat(a.schemaVersion()).isEqualTo(1);
        assertThat(a.weights().get(0).values()[0]).isEqualTo((2.0 * new SeededRandom(7).nextDouble() - 1.0) * 0.5);

        boolean someLarge = false;
        for (ParameterTensor t : a.weights()) {
            for (double v : t.values()) {
                assertThat(v).isBetween(-0.5, 0.5);
                someLarge |= Math.abs(v) > 0.25;
            }
        }
        assertThat(someLarge).isTrue();
        // goes red when biases are drawn randomly instead of starting at 0
        for (double[] bias : a.biases()) {
            for (double v : bias) {
                assertThat(v).isZero();
            }
        }

        int[][] expected = {{12, 3}, {14, 5}, {21, 6}};
        List<List<Integer>> hidden = List.of(List.of(), List.of(2), List.of(3));
        for (int i = 0; i < 3; i++) {
            ModelArchitecture arch2 = factory.architecture(TestConfigs.BASE_KEYS, TestConfigs.ACTION_KEYS, hidden.get(i));
            ModelParameters p = factory.initialise(arch2, 1, 0.5);
            assertThat(count(p)).as("weights " + hidden.get(i)).isEqualTo(expected[i][0]);
            assertThat(biasCount(p)).as("biases " + hidden.get(i)).isEqualTo(expected[i][1]);
        }

        ModelParameters zero = factory.initialise(arch, 3, 0.0);
        for (ParameterTensor t : zero.weights()) {
            for (double v : t.values()) {
                assertThat(v).isZero();
            }
        }
        assertThatThrownBy(() -> factory.initialise(arch, 1, -0.1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> factory.initialise(arch, 1, Double.NaN)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> factory.initialise(arch, 1, Double.POSITIVE_INFINITY))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void t15_extendInputs_mapsColumnsByKeyAndKeepsBehaviour() {
        List<String> oldKeys = List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right", "bonus_side");
        List<String> newKeys = List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right", "hazard_ahead", "bonus_side");
        ModelArchitecture from = factory.architecture(oldKeys, TestConfigs.ACTION_KEYS, List.of(2));
        ModelArchitecture to = factory.architecture(newKeys, TestConfigs.ACTION_KEYS, List.of(2));
        ModelParameters old = factory.initialise(from, 11, 0.5);

        ModelParameters extended = factory.extendInputs(from, old, to);

        ParameterTensor before = old.weights().get(0);
        ParameterTensor after = extended.weights().get(0);
        assertThat(after.rows()).isEqualTo(before.rows());
        assertThat(after.cols()).isEqualTo(6);
        int[] source = {0, 1, 2, 3, -1, 4};
        for (int r = 0; r < after.rows(); r++) {
            for (int c = 0; c < 6; c++) {
                double expected = source[c] < 0 ? 0.0 : before.values()[r * 5 + source[c]];
                // goes red when the new column is appended at the end instead of placed by key
                assertThat(after.values()[r * 6 + c]).as("row " + r + " col " + c).isEqualTo(expected);
            }
        }
        for (int k = 1; k < old.weights().size(); k++) {
            assertThat(Arrays.equals(old.weights().get(k).values(), extended.weights().get(k).values())).isTrue();
        }
        for (int k = 0; k < old.biases().size(); k++) {
            assertThat(Arrays.equals(old.biases().get(k), extended.biases().get(k))).isTrue();
        }
        assertThat(extended.schemaVersion()).isEqualTo(old.schemaVersion());
        new DenseModelValidator().validateDimensions(to, extended);

        DenseNetwork network = new DenseNetwork();
        ModelSnapshot oldModel = TestConfigs.snapshot(from, old);
        ModelSnapshot newModel = TestConfigs.snapshot(to, extended);
        SeededRandom rng = new SeededRandom(99);
        for (int i = 0; i < 20; i++) {
            double[] full = new double[6];
            for (int j = 0; j < 6; j++) {
                full[j] = Math.round(rng.nextDouble() * 4) - 2;
            }
            double[] qOld = network.predictQ(oldModel, new Observation(newKeys, full).select(oldKeys));
            double[] qNew = network.predictQ(newModel, full);
            for (int a = 0; a < 3; a++) {
                assertThat(qNew[a]).as("input " + i + " output " + a).isCloseTo(qOld[a], within(1e-12));
            }
        }
    }

    @Test
    void t16_extendInputs_rejectsMismatchingTargets() {
        List<String> keys5 = List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right", "hazard_ahead");
        ModelArchitecture from = factory.architecture(TestConfigs.BASE_KEYS, TestConfigs.ACTION_KEYS, List.of(2));
        ModelParameters params = factory.initialise(from, 1, 0.5);

        ModelArchitecture dropsKey = factory.architecture(
                List.of("wall_ahead", "goal_ahead", "goal_left", "hazard_ahead"), TestConfigs.ACTION_KEYS, List.of(2));
        assertThatThrownBy(() -> factory.extendInputs(from, params, dropsKey)).isInstanceOf(IllegalArgumentException.class);

        // goes red when the hidden-layer comparison is removed
        ModelArchitecture otherHiddenSize = factory.architecture(keys5, TestConfigs.ACTION_KEYS, List.of(3));
        assertThatThrownBy(() -> factory.extendInputs(from, params, otherHiddenSize))
                .isInstanceOf(IllegalArgumentException.class);
        ModelArchitecture otherHiddenCount = factory.architecture(keys5, TestConfigs.ACTION_KEYS, List.of());
        assertThatThrownBy(() -> factory.extendInputs(from, params, otherHiddenCount))
                .isInstanceOf(IllegalArgumentException.class);

        List<String> otherActions = new ArrayList<>(TestConfigs.ACTION_KEYS);
        otherActions.set(1, "MOVE_BACK");
        ModelArchitecture otherActionKeys = factory.architecture(keys5, otherActions, List.of(2));
        assertThatThrownBy(() -> factory.extendInputs(from, params, otherActionKeys))
                .isInstanceOf(IllegalArgumentException.class);

        ModelArchitecture fine = factory.architecture(keys5, TestConfigs.ACTION_KEYS, List.of(2));
        assertThat(factory.extendInputs(from, params, fine).weights().get(0).cols()).isEqualTo(5);
    }
}
