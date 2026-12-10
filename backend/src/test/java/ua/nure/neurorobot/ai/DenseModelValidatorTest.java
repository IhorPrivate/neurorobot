package ua.nure.neurorobot.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class DenseModelValidatorTest {

    private final DenseModelValidator validator = new DenseModelValidator();
    private final DenseModelFactory factory = new DenseModelFactory();

    private ModelArchitecture arch(List<Integer> hidden) {
        return factory.architecture(TestConfigs.BASE_KEYS, TestConfigs.ACTION_KEYS, hidden);
    }

    private static ModelParameters withTensor(ModelParameters p, int index, ParameterTensor replacement) {
        List<ParameterTensor> weights = new ArrayList<>(p.weights());
        weights.set(index, replacement);
        return new ModelParameters(p.schemaVersion(), weights, p.biases());
    }

    private static ModelParameters withBias(ModelParameters p, int index, double[] replacement) {
        List<double[]> biases = new ArrayList<>(p.biases());
        biases.set(index, replacement);
        return new ModelParameters(p.schemaVersion(), p.weights(), biases);
    }

    private static ModelParameters oneWeightBias(double weight, double bias) {
        return new ModelParameters(1, List.of(new ParameterTensor(1, 1, new double[] {weight})), List.of(new double[] {bias}));
    }

    @Test
    void t17_validateDimensions_acceptsFactoryOutputAndRejectsEachBrokenShape() {
        for (List<Integer> hidden : List.of(List.<Integer>of(), List.of(2), List.of(3), List.of(3, 2))) {
            ModelArchitecture a = arch(hidden);
            assertThatCode(() -> validator.validateDimensions(a, factory.initialise(a, 5, 0.5))).doesNotThrowAnyException();
        }

        ModelArchitecture a = arch(List.of(2));
        ModelParameters p = factory.initialise(a, 5, 0.5);
        ParameterTensor t0 = p.weights().get(0);

        // goes red when the cols check is removed: the wrong-cols tensor would pass
        ParameterTensor wrongRows = new ParameterTensor(t0.rows() + 1, t0.cols(), new double[(t0.rows() + 1) * t0.cols()]);
        assertThatThrownBy(() -> validator.validateDimensions(a, withTensor(p, 0, wrongRows)))
                .isInstanceOf(IllegalArgumentException.class);
        ParameterTensor wrongCols = new ParameterTensor(t0.rows(), t0.cols() + 1, new double[t0.rows() * (t0.cols() + 1)]);
        assertThatThrownBy(() -> validator.validateDimensions(a, withTensor(p, 0, wrongCols)))
                .isInstanceOf(IllegalArgumentException.class);
        ParameterTensor wrongLength = new ParameterTensor(t0.rows(), t0.cols(), new double[t0.values().length - 1]);
        assertThatThrownBy(() -> validator.validateDimensions(a, withTensor(p, 0, wrongLength)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> validator.validateDimensions(a, withBias(p, 1, new double[2])))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> validator.validateDimensions(a, withBias(p, 0, new double[3])))
                .isInstanceOf(IllegalArgumentException.class);
        ModelParameters oneTensor = new ModelParameters(1, p.weights().subList(0, 1), p.biases().subList(0, 1));
        assertThatThrownBy(() -> validator.validateDimensions(a, oneTensor)).isInstanceOf(IllegalArgumentException.class);
        ModelParameters extraTensor = new ModelParameters(1, new ArrayList<>(List.of(t0, t0, t0)), new ArrayList<>(
                List.of(p.biases().get(0), p.biases().get(1), p.biases().get(1))));
        assertThatThrownBy(() -> validator.validateDimensions(a, extraTensor)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> validator.validateDimensions(a, new ModelParameters(2, p.weights(), p.biases())))
                .isInstanceOf(IllegalArgumentException.class);

        List<String> obs = TestConfigs.BASE_KEYS;
        List<String> act = TestConfigs.ACTION_KEYS;
        LayerSpec in = new LayerSpec(LayerKind.INPUT, 4, Activation.LINEAR);
        LayerSpec hid = new LayerSpec(LayerKind.DENSE, 2, Activation.TANH);
        LayerSpec out = new LayerSpec(LayerKind.OUTPUT, 3, Activation.LINEAR);
        // layer kinds out of order
        ModelArchitecture middleIsOutput = new ModelArchitecture(1, obs, act,
                List.of(in, new LayerSpec(LayerKind.OUTPUT, 2, Activation.TANH), out));
        assertThatThrownBy(() -> validator.validateDimensions(middleIsOutput, p)).isInstanceOf(IllegalArgumentException.class);
        ModelArchitecture firstIsDense = new ModelArchitecture(1, obs, act,
                List.of(new LayerSpec(LayerKind.DENSE, 4, Activation.LINEAR), hid, out));
        assertThatThrownBy(() -> validator.validateDimensions(firstIsDense, p)).isInstanceOf(IllegalArgumentException.class);
        ModelArchitecture lastIsDense = new ModelArchitecture(1, obs, act,
                List.of(in, hid, new LayerSpec(LayerKind.DENSE, 3, Activation.LINEAR)));
        assertThatThrownBy(() -> validator.validateDimensions(lastIsDense, p)).isInstanceOf(IllegalArgumentException.class);
        // input units differ from the observation keys, output units from the action keys
        ModelArchitecture inputUnits = new ModelArchitecture(1, obs.subList(0, 3), act, a.layers());
        assertThatThrownBy(() -> validator.validateDimensions(inputUnits, p)).isInstanceOf(IllegalArgumentException.class);
        ModelArchitecture outputUnits = new ModelArchitecture(1, obs, act.subList(0, 2), a.layers());
        assertThatThrownBy(() -> validator.validateDimensions(outputUnits, p)).isInstanceOf(IllegalArgumentException.class);
        ModelArchitecture emptyLayer = new ModelArchitecture(1, obs, act,
                List.of(in, new LayerSpec(LayerKind.DENSE, 0, Activation.TANH), out));
        assertThatThrownBy(() -> validator.validateDimensions(emptyLayer, p)).isInstanceOf(IllegalArgumentException.class);
        ModelArchitecture oneLayer = new ModelArchitecture(1, obs, act, List.of(in));
        assertThatThrownBy(() -> validator.validateDimensions(oneLayer, p)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void t18_validateRanges_limitIsInclusive() {
        double limit = 1.0;

        // goes red when <= is turned into <: exactly the limit must pass
        assertThatCode(() -> validator.validateRanges(oneWeightBias(1.0, -1.0), limit)).doesNotThrowAnyException();
        assertThatCode(() -> validator.validateRanges(oneWeightBias(-1.0, 1.0), limit)).doesNotThrowAnyException();
        assertThatThrownBy(() -> validator.validateRanges(oneWeightBias(limit + 1e-9, 0), limit))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> validator.validateRanges(oneWeightBias(-limit - 1e-9, 0), limit))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> validator.validateRanges(oneWeightBias(0, limit + 1e-9), limit))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> validator.validateRanges(oneWeightBias(0, -limit - 1e-9), limit))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> validator.validateRanges(oneWeightBias(Double.NaN, 0), limit))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> validator.validateRanges(oneWeightBias(0, Double.NaN), limit))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void t19_validateFinite_rejectsNanAndInfinityInWeightsAndBiases() {
        assertThatCode(() -> validator.validateFinite(oneWeightBias(1e300, -1e300))).doesNotThrowAnyException();
        for (double bad : new double[] {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
            assertThatThrownBy(() -> validator.validateFinite(oneWeightBias(bad, 0)))
                    .as("weight " + bad).isInstanceOf(IllegalArgumentException.class);
            // goes red when biases are not checked
            assertThatThrownBy(() -> validator.validateFinite(oneWeightBias(0, bad)))
                    .as("bias " + bad).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void t20_computeHash_knownAnswerSensitivityAndSignedZero() {
        ModelParameters p = new ModelParameters(1, List.of(new ParameterTensor(2, 2, new double[] {0.5, -0.25, 1.0, 0.125})),
                List.of(new double[] {0.25, -0.5}));

        String hash = validator.computeHash(p);

        // goes red when the byte order is little endian; literal from an independent Python struct + hashlib run
        assertThat(hash).isEqualTo("4d45b8133ce4b3fe2cdbcc65456d99eb26db0214e4b247c49223bb7c5c7b2b7a");
        assertThat(hash).matches("[0-9a-f]{64}");
        assertThat(validator.computeHash(p)).isEqualTo(hash);

        ModelParameters oneUlp = new ModelParameters(1,
                List.of(new ParameterTensor(2, 2, new double[] {Math.nextUp(0.5), -0.25, 1.0, 0.125})),
                List.of(new double[] {0.25, -0.5}));
        assertThat(validator.computeHash(oneUlp)).isNotEqualTo(hash);

        ModelParameters positiveZero = new ModelParameters(1,
                List.of(new ParameterTensor(2, 2, new double[] {0.0, -0.25, 1.0, 0.0})), List.of(new double[] {0.25, 0.0}));
        ModelParameters negativeZero = new ModelParameters(1,
                List.of(new ParameterTensor(2, 2, new double[] {-0.0, -0.25, 1.0, -0.0})), List.of(new double[] {0.25, -0.0}));
        assertThat(validator.computeHash(negativeZero)).isEqualTo(validator.computeHash(positiveZero));
    }
}
