package ua.nure.neurorobot.ai;

import java.util.ArrayList;
import java.util.List;

/** Mutable working copy of a network: layer sizes, activations and flat row-major weights. Not thread-safe. */
final class NetworkParams {

    final int[] sizes;
    final Activation[] activations;
    final double[][] w;
    final double[][] b;

    private NetworkParams(int[] sizes, Activation[] activations, double[][] w, double[][] b) {
        this.sizes = sizes;
        this.activations = activations;
        this.w = w;
        this.b = b;
    }

    /**
     * Copies architecture and parameters into a working copy.
     *
     * @throws IllegalArgumentException on any shape mismatch
     */
    static NetworkParams of(ModelArchitecture architecture, ModelParameters parameters) {
        List<LayerSpec> layers = architecture.layers();
        int count = layers.size() - 1;
        if (count < 1) {
            throw new IllegalArgumentException("a network needs at least two layers");
        }
        if (parameters.weights().size() != count || parameters.biases().size() != count) {
            throw new IllegalArgumentException("expected " + count + " weight tensors and bias vectors");
        }
        int[] sizes = new int[count + 1];
        Activation[] activations = new Activation[count + 1];
        for (int k = 0; k <= count; k++) {
            sizes[k] = layers.get(k).units();
            activations[k] = layers.get(k).activation();
        }
        double[][] w = new double[count][];
        double[][] b = new double[count][];
        for (int k = 0; k < count; k++) {
            ParameterTensor t = parameters.weights().get(k);
            if (t.rows() != sizes[k + 1] || t.cols() != sizes[k] || t.values().length != t.rows() * t.cols()) {
                throw new IllegalArgumentException("weight tensor " + k + " does not match the layers");
            }
            double[] bias = parameters.biases().get(k);
            if (bias.length != t.rows()) {
                throw new IllegalArgumentException("bias vector " + k + " does not match the layers");
            }
            w[k] = t.values().clone();
            b[k] = bias.clone();
        }
        return new NetworkParams(sizes, activations, w, b);
    }

    /** @return deep copy */
    NetworkParams copy() {
        double[][] w2 = new double[w.length][];
        double[][] b2 = new double[b.length][];
        for (int k = 0; k < w.length; k++) {
            w2[k] = w[k].clone();
            b2[k] = b[k].clone();
        }
        return new NetworkParams(sizes.clone(), activations.clone(), w2, b2);
    }

    /** @return immutable parameters holding copies of the arrays */
    ModelParameters toParameters(int schemaVersion) {
        List<ParameterTensor> weights = new ArrayList<>(w.length);
        List<double[]> biases = new ArrayList<>(b.length);
        for (int k = 0; k < w.length; k++) {
            weights.add(new ParameterTensor(sizes[k + 1], sizes[k], w[k].clone()));
            biases.add(b[k].clone());
        }
        return new ModelParameters(schemaVersion, List.copyOf(weights), List.copyOf(biases));
    }

    /**
     * Forward pass; sums run in ascending index order.
     *
     * @throws IllegalArgumentException when {@code x} has the wrong length or a non-finite value
     */
    ForwardPass forward(double[] x) {
        if (x.length != sizes[0]) {
            throw new IllegalArgumentException("expected " + sizes[0] + " features, got " + x.length);
        }
        for (int i = 0; i < x.length; i++) {
            if (!Double.isFinite(x[i])) {
                throw new IllegalArgumentException("feature " + i + " is not finite");
            }
        }
        int count = w.length;
        double[][] z = new double[count + 1][];
        double[][] a = new double[count + 1][];
        z[0] = x.clone();
        a[0] = new double[x.length];
        for (int i = 0; i < x.length; i++) {
            a[0][i] = activate(activations[0], x[i]);
        }
        for (int k = 0; k < count; k++) {
            int cols = sizes[k];
            int rows = sizes[k + 1];
            z[k + 1] = new double[rows];
            a[k + 1] = new double[rows];
            for (int to = 0; to < rows; to++) {
                double s = 0.0;
                for (int from = 0; from < cols; from++) {
                    s += w[k][to * cols + from] * a[k][from];
                }
                z[k + 1][to] = s + b[k][to];
                a[k + 1][to] = activate(activations[k + 1], z[k + 1][to]);
            }
        }
        return new ForwardPass(z, a);
    }

    /** @return activation {@code f} applied to {@code z} */
    static double activate(Activation f, double z) {
        return switch (f) {
            case LINEAR -> z;
            case TANH -> StrictMath.tanh(z);
            case RELU -> z > 0 ? z : 0.0;
        };
    }

    /** @return derivative of {@code f} at {@code z}, given the activation {@code a} already computed */
    static double derivative(Activation f, double z, double a) {
        return switch (f) {
            case LINEAR -> 1.0;
            case TANH -> 1.0 - a * a;
            case RELU -> z > 0 ? 1.0 : 0.0;
        };
    }
}
