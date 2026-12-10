package ua.nure.neurorobot.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class DenseNetworkTest {

    private static final double EPS = 1e-12;
    private final DenseNetwork network = new DenseNetwork();

    private static ModelSnapshot custom(List<String> obs, List<String> actions, List<LayerSpec> layers, ModelParameters p) {
        return TestConfigs.snapshot(new ModelArchitecture(1, obs, actions, layers), p);
    }

    @Test
    void t05_predictQ_directModel_givesHandValues() {
        double[] q = network.predictQ(TestConfigs.referenceDirect(), new double[] {0, 1, 0, 1});

        // goes red when the bias is not added: MOVE_LEFT would be 0 instead of 0.05
        assertThat(q).hasSize(3);
        assertThat(q[0]).isCloseTo(0.5, within(EPS));
        assertThat(q[1]).isCloseTo(0.05, within(EPS));
        assertThat(q[2]).isCloseTo(0.3, within(EPS));
    }

    @Test
    void t06_predictQ_hiddenTanhModel_givesTanhBasedValues() {
        ModelSnapshot model = TestConfigs.referenceHidden2();
        double[][] inputs = {{0, 1, 1, 0}, {1, 1, 0, 1}, {1, 0, 0, 1}, {0, 1, 0, 0}};
        for (double[] x : inputs) {
            double h1 = StrictMath.tanh(x[1] - x[0]);
            double h2 = StrictMath.tanh(x[2] - x[3]);
            double[] expected = {h1, 0.5 * h2 + 0.05, -0.5 * h2};

            double[] q = network.predictQ(model, x);

            // goes red when the hidden activation is treated as linear: tanh(1) = 0.76 would show as 1
            for (int i = 0; i < 3; i++) {
                assertThat(q[i]).as("input " + Arrays.toString(x) + " output " + i).isCloseTo(expected[i], within(EPS));
            }
        }
    }

    @Test
    void t07_predictQ_reluAndLinearLayers_giveHandValues() {
        List<String> obs = List.of("a", "b");
        List<String> actions = List.of("y");
        double[] w0 = {1, 1, 1, -1};
        double[] w1 = {1, 0.5};
        ModelParameters p = TestConfigs.params(new double[][] {w0, w1}, new int[] {2, 2}, new double[][] {{0, 0}, {0.1}});
        ModelSnapshot relu = custom(obs, actions, List.of(
                new LayerSpec(LayerKind.INPUT, 2, Activation.LINEAR),
                new LayerSpec(LayerKind.DENSE, 2, Activation.RELU),
                new LayerSpec(LayerKind.OUTPUT, 1, Activation.LINEAR)), p);
        ModelSnapshot linear = custom(obs, actions, List.of(
                new LayerSpec(LayerKind.INPUT, 2, Activation.LINEAR),
                new LayerSpec(LayerKind.DENSE, 2, Activation.LINEAR),
                new LayerSpec(LayerKind.OUTPUT, 1, Activation.LINEAR)), p);

        // input [2, -3]: hidden sums -1 and 5; RELU gives 0 and 5, LINEAR keeps -1 and 5
        // goes red when RELU returns z: the first output would be -1 + 2.5 + 0.1 = 1.6
        assertThat(network.predictQ(relu, new double[] {2, -3})[0]).isCloseTo(2.6, within(EPS));
        assertThat(network.predictQ(linear, new double[] {2, -3})[0]).isCloseTo(1.6, within(EPS));
        // input [3, 1]: both sums positive, both activations agree
        assertThat(network.predictQ(relu, new double[] {3, 1})[0]).isCloseTo(5.1, within(EPS));
        // input [1, 1]: sums 2 and 0; RELU(0) is 0
        assertThat(network.predictQ(relu, new double[] {1, 1})[0]).isCloseTo(2.1, within(EPS));
    }

    @Test
    void t08_trace_showsTheRealForwardPass() {
        ModelSnapshot model = TestConfigs.referenceHidden2();
        double[] x = {0, 0, 1, 0};

        DecisionTrace trace = network.trace(model, x);

        double h2 = StrictMath.tanh(1.0);
        assertThat(trace.weightedSums()).hasSize(3);
        assertThat(trace.activations()).hasSize(3);
        assertThat(trace.weightedSums().get(0)).containsExactly(x);
        assertThat(trace.activations().get(0)).containsExactly(x);
        assertThat(trace.weightedSums().get(1)).containsExactly(new double[] {0.0, 1.0}, within(EPS));
        assertThat(trace.activations().get(1)).containsExactly(new double[] {0.0, h2}, within(EPS));
        assertThat(trace.weightedSums().get(2)[1]).isCloseTo(0.5 * h2 + 0.05, within(EPS));

        assertThat(trace.edges()).hasSize(4 * 2 + 2 * 3);
        int n = 0;
        int[][] shape = {{4, 2}, {2, 3}};
        for (int layer = 0; layer < 2; layer++) {
            for (int to = 0; to < shape[layer][1]; to++) {
                for (int from = 0; from < shape[layer][0]; from++) {
                    TraceEdge e = trace.edges().get(n++);
                    assertThat(new int[] {e.layer(), e.to(), e.from()}).containsExactly(layer, to, from);
                    double weight = model.parameters().weights().get(layer).values()[to * shape[layer][0] + from];
                    assertThat(e.weight()).isEqualTo(weight);
                    // goes red when the edge input is the weighted sum of the previous layer instead of its activation
                    assertThat(e.input()).isEqualTo(trace.activations().get(layer)[from]);
                    assertThat(e.contribution()).isEqualTo(e.weight() * e.input());
                }
            }
        }

        assertThat(Arrays.equals(trace.qValues(), network.predictQ(model, x))).isTrue();
        assertThat(trace.chosenAction()).isEqualTo(1);
    }

    @Test
    void t09_chooseAction_largestAvailableTieToLowerIndex() {
        List<String> keys = TestConfigs.ACTION_KEYS;
        List<String> all = List.of("MOVE_FORWARD", "MOVE_LEFT", "MOVE_RIGHT");

        assertThat(network.chooseAction(new double[] {0.1, 0.9, 0.5}, keys, all)).isEqualTo(1);
        // goes red when ties go to the later index (>= instead of >)
        assertThat(network.chooseAction(new double[] {0.5, 0.5, 0.2}, keys, all)).isEqualTo(0);
        assertThat(network.chooseAction(new double[] {0.2, 0.5, 0.5}, keys, all)).isEqualTo(1);
        assertThat(network.chooseAction(new double[] {0.3, 0.3, 0.3}, keys, all)).isEqualTo(0);
        assertThat(network.chooseAction(new double[] {0.1, 0.9, 0.5}, keys, List.of("MOVE_FORWARD", "MOVE_RIGHT")))
                .isEqualTo(2);
        assertThat(network.chooseAction(new double[] {0.9, 0.1, 0.5}, keys, List.of("MOVE_LEFT"))).isEqualTo(1);
        assertThatThrownBy(() -> network.chooseAction(new double[] {0.1, 0.9, 0.5}, keys, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> network.chooseAction(new double[] {0.1, 0.9}, keys, all))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void t10_predictQ_wrongLengthOrNonFiniteFeature_throwsIllegalArgument() {
        ModelSnapshot model = TestConfigs.referenceDirect();

        // goes red when the length check is removed: the short vector would fail with another exception or pass
        assertThatThrownBy(() -> network.predictQ(model, new double[] {0, 1, 0})).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> network.predictQ(model, new double[] {0, 1, 0, 1, 0}))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> network.predictQ(model, new double[] {0, Double.NaN, 0, 1}))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> network.predictQ(model, new double[] {0, 1, Double.POSITIVE_INFINITY, 1}))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void t11_predictQ_twoDenseLayers_givesHandValues() {
        List<String> obs = List.of("a", "b");
        ModelArchitecture arch = new DenseModelFactory().architecture(obs, TestConfigs.ACTION_KEYS, List.of(3, 2));
        double[] w0 = {1, 0, 0, 1, 1, 1};
        double[] w1 = {1, 0, 0, 0, 1, 2};
        double[] w2 = {1, 0, 0, 1, 1, -1};
        ModelParameters p = TestConfigs.params(new double[][] {w0, w1, w2}, new int[] {2, 3, 2},
                new double[][] {{0, 0, 0}, {0.1, -0.1}, {0, 0, 0.05}});

        double[] q = network.predictQ(TestConfigs.snapshot(arch, p), new double[] {0.5, -0.5});

        double[] a1 = {StrictMath.tanh(0.5), StrictMath.tanh(-0.5), StrictMath.tanh(0.0)};
        double[] a2 = {StrictMath.tanh(a1[0] + 0.1), StrictMath.tanh(a1[1] + 2 * a1[2] - 0.1)};
        double[] expected = {a2[0], a2[1], a2[0] - a2[1] + 0.05};
        // goes red when the forward loop stops after the first weight tensor: the output would have 3 hidden values
        assertThat(q).hasSize(3);
        for (int i = 0; i < 3; i++) {
            assertThat(q[i]).as("output " + i).isCloseTo(expected[i], within(EPS));
        }
    }
}
