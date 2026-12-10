package ua.nure.neurorobot.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class NetworkParamsTest {

    private final DenseModelFactory factory = new DenseModelFactory();
    private final ModelArchitecture arch = factory.architecture(TestConfigs.BASE_KEYS, TestConfigs.ACTION_KEYS, List.of(2));
    private final ModelParameters source = factory.initialise(arch, 3, 0.5);

    @Test
    void t21_ofCopyAndToParameters_areDeepCopiesAndMismatchingShapesThrow() {
        double firstWeight = source.weights().get(0).values()[0];
        NetworkParams net = NetworkParams.of(arch, source);

        // of: changing the working copy leaves the source alone, changing the source leaves the working copy alone
        net.w[0][0] = 9.0;
        net.b[1][0] = 9.0;
        assertThat(source.weights().get(0).values()[0]).isEqualTo(firstWeight);
        assertThat(source.biases().get(1)[0]).isZero();
        net.w[0][0] = firstWeight;
        net.b[1][0] = 0.0;
        source.weights().get(1).values()[0] = 7.0;
        assertThat(net.w[1][0]).isNotEqualTo(7.0);
        source.weights().get(1).values()[0] = net.w[1][0];

        // goes red when copy shares the weight arrays: writing to the copy would show in the original
        NetworkParams copy = net.copy();
        copy.w[0][1] = 5.0;
        copy.b[0][0] = 5.0;
        assertThat(net.w[0][1]).isEqualTo(source.weights().get(0).values()[1]);
        assertThat(net.b[0][0]).isZero();
        net.w[1][1] = -4.0;
        assertThat(copy.w[1][1]).isNotEqualTo(-4.0);
        assertThat(copy.sizes).containsExactly(net.sizes);
        assertThat(copy.activations).containsExactly(net.activations);

        ModelParameters out = net.toParameters(1);
        assertThat(out.schemaVersion()).isEqualTo(1);
        assertThat(out.weights().get(1).values()[1]).isEqualTo(-4.0);
        out.weights().get(1).values()[1] = 8.0;
        out.biases().get(0)[1] = 8.0;
        assertThat(net.w[1][1]).isEqualTo(-4.0);
        assertThat(net.b[0][1]).isZero();
        net.w[0][2] = 6.0;
        assertThat(out.weights().get(0).values()[2]).isNotEqualTo(6.0);
        assertThat(out.weights().get(0).rows()).isEqualTo(2);
        assertThat(out.weights().get(0).cols()).isEqualTo(4);

        // mismatching shapes are refused
        ParameterTensor t0 = source.weights().get(0);
        ParameterTensor t1 = source.weights().get(1);

        ModelParameters oneTensor = new ModelParameters(1, List.of(t0), List.of(source.biases().get(0)));
        assertThatThrownBy(() -> NetworkParams.of(arch, oneTensor)).isInstanceOf(IllegalArgumentException.class);
        ModelParameters wrongRows = new ModelParameters(1,
                List.of(new ParameterTensor(3, 4, new double[12]), t1), source.biases());
        assertThatThrownBy(() -> NetworkParams.of(arch, wrongRows)).isInstanceOf(IllegalArgumentException.class);
        ModelParameters wrongCols = new ModelParameters(1,
                List.of(new ParameterTensor(2, 5, new double[10]), t1), source.biases());
        assertThatThrownBy(() -> NetworkParams.of(arch, wrongCols)).isInstanceOf(IllegalArgumentException.class);
        ModelParameters wrongLength = new ModelParameters(1,
                List.of(new ParameterTensor(2, 4, new double[7]), t1), source.biases());
        assertThatThrownBy(() -> NetworkParams.of(arch, wrongLength)).isInstanceOf(IllegalArgumentException.class);
        List<double[]> badBiases = new ArrayList<>(source.biases());
        badBiases.set(0, new double[3]);
        ModelParameters wrongBias = new ModelParameters(1, source.weights(), badBiases);
        assertThatThrownBy(() -> NetworkParams.of(arch, wrongBias)).isInstanceOf(IllegalArgumentException.class);
        ModelArchitecture oneLayer = new ModelArchitecture(1, TestConfigs.BASE_KEYS, TestConfigs.ACTION_KEYS,
                List.of(new LayerSpec(LayerKind.INPUT, 4, Activation.LINEAR)));
        assertThatThrownBy(() -> NetworkParams.of(oneLayer, source)).isInstanceOf(IllegalArgumentException.class);
    }
}
