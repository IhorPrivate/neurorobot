package ua.nure.neurorobot.ai;

import java.util.ArrayList;
import java.util.List;

/** Builds dense architectures and their seeded initial parameters. Stateless and thread-safe. */
public class DenseModelFactory implements ModelFactory {

    private static final int SCHEMA_VERSION = 1;

    /** Creates the factory. */
    public DenseModelFactory() {
    }

    @Override
    public ModelArchitecture architecture(List<String> observationKeys, List<String> actionKeys, List<Integer> hiddenLayerSizes) {
        requireKeys("observation", observationKeys);
        requireKeys("action", actionKeys);
        for (Integer h : hiddenLayerSizes) {
            if (h == null || h < 1) {
                throw new IllegalArgumentException("hidden layer size must be at least 1: " + h);
            }
        }
        List<LayerSpec> layers = new ArrayList<>();
        layers.add(new LayerSpec(LayerKind.INPUT, observationKeys.size(), Activation.LINEAR));
        for (Integer h : hiddenLayerSizes) {
            layers.add(new LayerSpec(LayerKind.DENSE, h, Activation.TANH));
        }
        layers.add(new LayerSpec(LayerKind.OUTPUT, actionKeys.size(), Activation.LINEAR));
        return new ModelArchitecture(SCHEMA_VERSION, List.copyOf(observationKeys), List.copyOf(actionKeys), List.copyOf(layers));
    }

    @Override
    public ModelParameters initialise(ModelArchitecture architecture, long seed, double range) {
        if (!Double.isFinite(range) || range < 0) {
            throw new IllegalArgumentException("range must be finite and not negative: " + range);
        }
        List<LayerSpec> layers = architecture.layers();
        SeededRandom rng = new SeededRandom(seed);
        List<ParameterTensor> weights = new ArrayList<>();
        List<double[]> biases = new ArrayList<>();
        for (int k = 0; k + 1 < layers.size(); k++) {
            int cols = layers.get(k).units();
            int rows = layers.get(k + 1).units();
            double[] values = new double[rows * cols];
            for (int idx = 0; idx < values.length; idx++) {
                values[idx] = (2.0 * rng.nextDouble() - 1.0) * range;
            }
            weights.add(new ParameterTensor(rows, cols, values));
            biases.add(new double[rows]);
        }
        return new ModelParameters(SCHEMA_VERSION, List.copyOf(weights), List.copyOf(biases));
    }

    @Override
    public ModelParameters extendInputs(ModelArchitecture from, ModelParameters parameters, ModelArchitecture to) {
        if (!to.observationKeys().containsAll(from.observationKeys())) {
            throw new IllegalArgumentException("the new architecture drops an observation key");
        }
        requireKeys("observation", to.observationKeys());
        List<String> keptOrder = to.observationKeys().stream().filter(from.observationKeys()::contains).toList();
        if (!keptOrder.equals(from.observationKeys())) {
            throw new IllegalArgumentException("the old observation keys changed their relative order");
        }
        if (!from.actionKeys().equals(to.actionKeys())) {
            throw new IllegalArgumentException("action keys differ");
        }
        List<LayerSpec> a = from.layers();
        List<LayerSpec> b = to.layers();
        if (a.size() != b.size()) {
            throw new IllegalArgumentException("layer count differs");
        }
        for (int i = 1; i < a.size(); i++) {
            if (!a.get(i).equals(b.get(i))) {
                throw new IllegalArgumentException("layer " + i + " differs");
            }
        }
        new DenseModelValidator().validateDimensions(from, parameters);
        ParameterTensor old = parameters.weights().get(0);
        int rows = old.rows();
        int oldCols = old.cols();
        int newCols = to.observationKeys().size();
        double[] values = new double[rows * newCols];
        for (int c = 0; c < newCols; c++) {
            int src = from.observationKeys().indexOf(to.observationKeys().get(c));
            if (src < 0) {
                continue;
            }
            for (int r = 0; r < rows; r++) {
                values[r * newCols + c] = old.values()[r * oldCols + src];
            }
        }
        List<ParameterTensor> weights = new ArrayList<>();
        weights.add(new ParameterTensor(rows, newCols, values));
        for (int k = 1; k < parameters.weights().size(); k++) {
            ParameterTensor t = parameters.weights().get(k);
            weights.add(new ParameterTensor(t.rows(), t.cols(), t.values().clone()));
        }
        List<double[]> biases = new ArrayList<>();
        for (double[] bias : parameters.biases()) {
            biases.add(bias.clone());
        }
        return new ModelParameters(parameters.schemaVersion(), List.copyOf(weights), List.copyOf(biases));
    }

    private static void requireKeys(String what, List<String> keys) {
        if (keys.isEmpty()) {
            throw new IllegalArgumentException(what + " keys must not be empty");
        }
        for (int i = 0; i < keys.size(); i++) {
            if (keys.indexOf(keys.get(i)) != i) {
                throw new IllegalArgumentException(what + " keys must not repeat");
            }
        }
    }
}
