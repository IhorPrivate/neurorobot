package ua.nure.neurorobot.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class DqnUpdateTest {

    private static final double EPS = 1e-12;

    /** Network without hidden layer: {@code inputs} inputs, {@code outputs} outputs, given weights and biases. */
    private static NetworkParams direct(int inputs, int outputs, double[] weights, double[] biases) {
        List<String> obs = new ArrayList<>();
        for (int i = 0; i < inputs; i++) {
            obs.add("x" + i);
        }
        List<String> act = new ArrayList<>();
        for (int i = 0; i < outputs; i++) {
            act.add("y" + i);
        }
        ModelArchitecture arch = new ModelArchitecture(1, obs, act, List.of(
                new LayerSpec(LayerKind.INPUT, inputs, Activation.LINEAR),
                new LayerSpec(LayerKind.OUTPUT, outputs, Activation.LINEAR)));
        ModelParameters p = new ModelParameters(1, List.of(new ParameterTensor(outputs, inputs, weights.clone())),
                List.of(biases.clone()));
        return NetworkParams.of(arch, p);
    }

    private static Transition t(double[] s, int a, double r, double[] s2, boolean terminal) {
        return new Transition(s, a, r, s2, terminal);
    }

    /** Random network with hidden layers, non-zero biases, 4 inputs and 3 outputs. */
    private static NetworkParams hidden(List<Integer> hiddenSizes, long seed) {
        DenseModelFactory factory = new DenseModelFactory();
        ModelArchitecture arch = factory.architecture(TestConfigs.BASE_KEYS, TestConfigs.ACTION_KEYS, hiddenSizes);
        NetworkParams net = NetworkParams.of(arch, factory.initialise(arch, seed, 0.8));
        SeededRandom rng = new SeededRandom(seed + 1000);
        for (double[] bias : net.b) {
            for (int i = 0; i < bias.length; i++) {
                bias[i] = 0.6 * (rng.nextDouble() - 0.5);
            }
        }
        return net;
    }

    private static List<Transition> batch(long seed, int size) {
        SeededRandom rng = new SeededRandom(seed);
        List<Transition> out = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            double[] s = new double[4];
            double[] s2 = new double[4];
            for (int j = 0; j < 4; j++) {
                s[j] = 2 * rng.nextDouble() - 1;
                s2[j] = 2 * rng.nextDouble() - 1;
            }
            out.add(t(s, rng.nextInt(3), 2 * rng.nextDouble() - 1, s2, i == 1));
        }
        return out;
    }

    @Test
    void t24_gradientStep_movesTheWeightTowardsTheTarget() {
        NetworkParams net = direct(1, 1, new double[] {0.5}, new double[] {0.0});
        List<Transition> batch = List.of(t(new double[] {1}, 0, 1.0, new double[] {1}, true));

        Gradients g = DqnUpdate.gradients(net, net.copy(), batch, 0.9, 1.0);
        assertThat(g.w()[0][0]).isCloseTo(-0.5, within(EPS));
        assertThat(g.b()[0][0]).isCloseTo(-0.5, within(EPS));
        assertThat(g.meanLoss()).isCloseTo(0.125, within(EPS));

        DqnUpdate.apply(net, g, 0.05, 1.0);

        // goes red when the gradient is added instead of subtracted: the weight would fall to 0.475
        assertThat(net.w[0][0]).isCloseTo(0.525, within(EPS));
        assertThat(net.b[0][0]).isCloseTo(0.025, within(EPS));
    }

    @Test
    void t25_nonTerminalTarget_usesTheTargetNetworkAndGamma() {
        NetworkParams online = direct(1, 2, new double[] {0.5, 0.25}, new double[] {0, 0});
        NetworkParams target = direct(1, 2, new double[] {1.0, 3.0}, new double[] {0, 0});
        List<Transition> batch = List.of(t(new double[] {1}, 1, 0.1, new double[] {2}, false));

        // target network Q of the next state is [2, 6]; the online network would say [1, 0.5]
        // y = 0.1 + 0.5 * 6 = 3.1; q = 0.25; d = -2.85; the huber delta is large, so the gradient is d
        // goes red when the online network values the next state: y would be 0.6 and d = -0.35
        Gradients g = DqnUpdate.gradients(online, target, batch, 0.5, 100.0);

        assertThat(g.w()[0][0]).isCloseTo(0.0, within(EPS));
        assertThat(g.w()[0][1]).isCloseTo(-2.85, within(EPS));
        assertThat(g.b()[0][0]).isCloseTo(0.0, within(EPS));
        assertThat(g.b()[0][1]).isCloseTo(-2.85, within(EPS));
        assertThat(g.meanLoss()).isCloseTo(0.5 * 2.85 * 2.85, within(EPS));

        Gradients terminal = DqnUpdate.gradients(online, target,
                List.of(t(new double[] {1}, 1, 0.1, new double[] {2}, true)), 0.5, 100.0);
        assertThat(terminal.b()[0][1]).isCloseTo(0.25 - 0.1, within(EPS));
    }

    @Test
    void t26_huber_clipsTheGradientAndSetsTheLoss() {
        NetworkParams net = direct(1, 1, new double[] {0.0}, new double[] {0.0});

        // goes red when the raw TD error is the gradient: 3 instead of 1
        Gradients up = DqnUpdate.gradients(net, net.copy(), List.of(t(new double[] {1}, 0, -3.0, new double[] {1}, true)), 0.9, 1.0);
        assertThat(up.w()[0][0]).isCloseTo(1.0, within(EPS));
        assertThat(up.b()[0][0]).isCloseTo(1.0, within(EPS));
        assertThat(up.meanLoss()).isCloseTo(1.0 * (3.0 - 0.5 * 1.0), within(EPS));

        Gradients down = DqnUpdate.gradients(net, net.copy(), List.of(t(new double[] {1}, 0, 3.0, new double[] {1}, true)), 0.9, 1.0);
        assertThat(down.w()[0][0]).isCloseTo(-1.0, within(EPS));
        assertThat(down.meanLoss()).isCloseTo(2.5, within(EPS));

        Gradients inside = DqnUpdate.gradients(net, net.copy(), List.of(t(new double[] {1}, 0, -0.5, new double[] {1}, true)), 0.9, 1.0);
        assertThat(inside.w()[0][0]).isCloseTo(0.5, within(EPS));
        assertThat(inside.meanLoss()).isCloseTo(0.125, within(EPS));

        Gradients wide = DqnUpdate.gradients(net, net.copy(), List.of(t(new double[] {1}, 0, -3.0, new double[] {1}, true)), 0.9, 2.0);
        assertThat(wide.w()[0][0]).isCloseTo(2.0, within(EPS));
        assertThat(wide.meanLoss()).isCloseTo(2.0 * (3.0 - 1.0), within(EPS));
    }

    private static void checkAgainstFiniteDifferences(List<Integer> hiddenSizes, double huberDelta, String label) {
        NetworkParams online = hidden(hiddenSizes, 21);
        NetworkParams target = hidden(hiddenSizes, 22);
        List<Transition> batch = batch(5, 4);
        double eps = 1e-6;

        Gradients g = DqnUpdate.gradients(online, target, batch, 0.9, huberDelta);

        for (int k = 0; k < online.w.length; k++) {
            for (int i = 0; i < online.w[k].length; i++) {
                double saved = online.w[k][i];
                online.w[k][i] = saved + eps;
                double plus = DqnUpdate.gradients(online, target, batch, 0.9, huberDelta).meanLoss();
                online.w[k][i] = saved - eps;
                double minus = DqnUpdate.gradients(online, target, batch, 0.9, huberDelta).meanLoss();
                online.w[k][i] = saved;
                assertThat(g.w()[k][i]).as(label + " w[" + k + "][" + i + "]").isCloseTo((plus - minus) / (2 * eps), within(1e-6));
            }
            for (int i = 0; i < online.b[k].length; i++) {
                double saved = online.b[k][i];
                online.b[k][i] = saved + eps;
                double plus = DqnUpdate.gradients(online, target, batch, 0.9, huberDelta).meanLoss();
                online.b[k][i] = saved - eps;
                double minus = DqnUpdate.gradients(online, target, batch, 0.9, huberDelta).meanLoss();
                online.b[k][i] = saved;
                assertThat(g.b()[k][i]).as(label + " b[" + k + "][" + i + "]").isCloseTo((plus - minus) / (2 * eps), within(1e-6));
            }
        }
    }

    @Test
    void t27_gradients_matchFiniteDifferencesInBothHuberRegions() {
        // goes red when the tanh derivative is left out of back-propagation: the hidden-layer gradients are then off
        checkAgainstFiniteDifferences(List.of(3), 100.0, "[3] quadratic");
        checkAgainstFiniteDifferences(List.of(3, 2), 100.0, "[3,2] quadratic");
        checkAgainstFiniteDifferences(List.of(3), 0.01, "[3] linear");
        checkAgainstFiniteDifferences(List.of(3, 2), 0.01, "[3,2] linear");
    }

    @Test
    void t28_gradients_areTheMeanNotTheSum() {
        NetworkParams online = hidden(List.of(3), 31);
        NetworkParams target = hidden(List.of(3), 32);
        Transition one = batch(8, 1).get(0);

        Gradients single = DqnUpdate.gradients(online, target, List.of(one), 0.9, 1.0);
        // goes red when the division by the batch size is removed: the pair would give twice the gradient
        Gradients pair = DqnUpdate.gradients(online, target, List.of(one, one), 0.9, 1.0);

        for (int k = 0; k < single.w().length; k++) {
            assertThat(Arrays.equals(pair.w()[k], single.w()[k])).as("w " + k).isTrue();
            assertThat(Arrays.equals(pair.b()[k], single.b()[k])).as("b " + k).isTrue();
        }
        assertThat(pair.meanLoss()).isEqualTo(single.meanLoss());
    }

    @Test
    void t29_apply_landsExactlyOnTheBound() {
        NetworkParams net = direct(1, 1, new double[] {0.5}, new double[] {0.0});
        Gradients up = DqnUpdate.gradients(net, net.copy(), List.of(t(new double[] {1}, 0, 5.0, new double[] {1}, true)), 0.9, 1.0);

        // gradient -1 and learning rate 2.0: the plain step would end at 2.5 and 2.0
        // goes red when the clamp is removed after the update
        DqnUpdate.apply(net, up, 2.0, 0.7);
        assertThat(net.w[0][0]).isEqualTo(0.7);
        assertThat(net.b[0][0]).isEqualTo(0.7);

        NetworkParams low = direct(1, 1, new double[] {-0.5}, new double[] {0.0});
        Gradients down = DqnUpdate.gradients(low, low.copy(), List.of(t(new double[] {1}, 0, -5.0, new double[] {1}, true)), 0.9, 1.0);
        DqnUpdate.apply(low, down, 2.0, 0.7);
        assertThat(low.w[0][0]).isEqualTo(-0.7);
        assertThat(low.b[0][0]).isEqualTo(-0.7);

        NetworkParams inside = direct(1, 1, new double[] {0.5}, new double[] {0.0});
        DqnUpdate.apply(inside, up, 0.1, 0.7);
        assertThat(inside.w[0][0]).isCloseTo(0.6, within(EPS));
    }

    @Test
    void t30_nonFiniteValues_throwArithmeticException() {
        NetworkParams net = direct(1, 1, new double[] {0.5}, new double[] {0.0});
        List<Transition> large = List.of(t(new double[] {1}, 0, 1e20, new double[] {1}, true));
        Gradients g = DqnUpdate.gradients(net, net.copy(), large, 0.9, 1e300);
        assertThat(g.w()[0][0]).isFinite();

        // goes red when the isFinite check is removed: the clamp would turn -Infinity into -1 and hide the overflow
        assertThatThrownBy(() -> DqnUpdate.apply(net, g, 1e300, 1.0)).isInstanceOf(ArithmeticException.class);

        assertThatThrownBy(() -> DqnUpdate.gradients(net, net.copy(),
                List.of(t(new double[] {1}, 0, Double.NaN, new double[] {1}, true)), 0.9, 1.0))
                .isInstanceOf(ArithmeticException.class);
        assertThatThrownBy(() -> DqnUpdate.gradients(net, net.copy(),
                List.of(t(new double[] {1}, 0, Double.POSITIVE_INFINITY, new double[] {1}, true)), 0.9, 1.0))
                .isInstanceOf(ArithmeticException.class);
    }
}
