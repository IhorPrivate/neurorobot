package ua.nure.neurorobot.ai;

import java.util.List;

/** Back-propagation of the Huber-loss DQN objective and the clipped gradient step. */
final class DqnUpdate {

    private DqnUpdate() {}

    /**
     * Mean gradients of the batch, computed with the online weights as they are now.
     *
     * @throws ArithmeticException when a temporal-difference error is not finite
     */
    static Gradients gradients(
            NetworkParams online, NetworkParams target, List<Transition> batch, double gamma, double huberDelta) {
        int[] sizes = online.sizes;
        int top = sizes.length - 1;
        double[][] gw = new double[top][];
        double[][] gb = new double[top][];
        for (int k = 0; k < top; k++) {
            gw[k] = new double[online.w[k].length];
            gb[k] = new double[online.b[k].length];
        }
        double lossSum = 0.0;
        for (Transition t : batch) {
            ForwardPass p = online.forward(t.state());
            double[] q = p.a()[top];
            double y;
            if (t.terminal()) {
                y = t.reward();
            } else {
                double[] q2 = target.forward(t.nextState()).a()[top];
                double m = q2[0];
                for (int j = 1; j < q2.length; j++) {
                    m = Math.max(m, q2[j]);
                }
                y = t.reward() + gamma * m;
            }
            int a = t.action();
            double d = q[a] - y;
            if (!Double.isFinite(d)) {
                throw new ArithmeticException("non-finite temporal-difference error");
            }
            double abs = Math.abs(d);
            double g = abs <= huberDelta ? d : huberDelta * Math.signum(d);
            lossSum += abs <= huberDelta ? 0.5 * d * d : huberDelta * (abs - 0.5 * huberDelta);

            double[][] delta = new double[sizes.length][];
            delta[top] = new double[sizes[top]];
            delta[top][a] = g * NetworkParams.derivative(online.activations[top], p.z()[top][a], p.a()[top][a]);
            for (int k = top - 1; k >= 0; k--) {
                int cols = sizes[k];
                int rows = sizes[k + 1];
                for (int to = 0; to < rows; to++) {
                    for (int from = 0; from < cols; from++) {
                        gw[k][to * cols + from] += delta[k + 1][to] * p.a()[k][from];
                    }
                    gb[k][to] += delta[k + 1][to];
                }
                if (k >= 1) {
                    delta[k] = new double[cols];
                    for (int from = 0; from < cols; from++) {
                        double s = 0.0;
                        for (int to = 0; to < rows; to++) {
                            s += online.w[k][to * cols + from] * delta[k + 1][to];
                        }
                        delta[k][from] = s * NetworkParams.derivative(online.activations[k], p.z()[k][from], p.a()[k][from]);
                    }
                }
            }
        }
        double n = batch.size();
        for (int k = 0; k < top; k++) {
            for (int i = 0; i < gw[k].length; i++) {
                gw[k][i] /= n;
            }
            for (int i = 0; i < gb[k].length; i++) {
                gb[k][i] /= n;
            }
        }
        return new Gradients(gw, gb, lossSum / n);
    }

    /**
     * One gradient-descent step in place, every parameter clamped to [-clip, clip] after the finite check.
     *
     * @throws ArithmeticException when a new parameter is NaN or infinite
     */
    static void apply(NetworkParams online, Gradients g, double learningRate, double clip) {
        for (int k = 0; k < online.w.length; k++) {
            step(online.w[k], g.w()[k], learningRate, clip);
            step(online.b[k], g.b()[k], learningRate, clip);
        }
    }

    private static void step(double[] values, double[] grad, double learningRate, double clip) {
        for (int i = 0; i < values.length; i++) {
            double v = values[i] - learningRate * grad[i];
            if (!Double.isFinite(v)) {
                throw new ArithmeticException("non-finite parameter");
            }
            values[i] = Math.clamp(v, -clip, clip);
        }
    }
}
