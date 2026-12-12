package ua.nure.neurorobot.models.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static ua.nure.neurorobot.models.service.ModelTestData.ACTIONS;
import static ua.nure.neurorobot.models.service.ModelTestData.BASE_KEYS;
import static ua.nure.neurorobot.models.service.ModelTestData.FACTORY;
import static ua.nure.neurorobot.models.service.ModelTestData.assertCode;
import static ua.nure.neurorobot.models.service.ModelTestData.directArchitecture;
import static ua.nure.neurorobot.models.service.ModelTestData.hiddenArchitecture;
import static ua.nure.neurorobot.models.service.ModelTestData.observationKeys;
import static ua.nure.neurorobot.models.service.ModelTestData.referenceDirect;
import static ua.nure.neurorobot.models.service.ModelTestData.referenceHidden;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.ai.Activation;
import ua.nure.neurorobot.ai.DecisionTrace;
import ua.nure.neurorobot.ai.DenseNetwork;
import ua.nure.neurorobot.ai.LayerKind;
import ua.nure.neurorobot.ai.ModelArchitecture;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.models.dto.DecisionTraceResponse;
import ua.nure.neurorobot.models.dto.TraceEdgeDto;
import ua.nure.neurorobot.models.dto.TraceLayerDto;
import ua.nure.neurorobot.models.dto.TraceNeuronDto;
import ua.nure.neurorobot.models.dto.TraceSourceDto;

class TraceAssemblerTest {

    private static final UUID MODEL_ID = UUID.fromString("00000000-0000-0000-0000-0000000000c1");
    private static final double TOLERANCE = 1e-12;

    @Test
    @DisplayName("T14 reference direct model, x=[1,1,0,0]: scores -0.5, 0.05, 0.0, chosen MOVE_LEFT, keys on INPUT and OUTPUT, 12 edges")
    void toResponse_directModel_mapsTheForwardPass() {
        ModelSnapshot model = new ModelSnapshot(MODEL_ID, 3, null, directArchitecture(), referenceDirect(), "h");
        double[] x = {1, 1, 0, 0};
        DecisionTrace trace = new DenseNetwork().trace(model, x);

        DecisionTraceResponse response = TraceAssembler.toResponse(model, x, trace, null);

        assertThat(response.modelId()).isEqualTo(MODEL_ID);
        assertThat(response.revision()).isEqualTo(3);
        assertThat(response.source()).isNull();
        assertThat(response.observationKeys()).containsExactlyElementsOf(BASE_KEYS);
        assertThat(response.observation()).containsExactly(1.0, 1.0, 0.0, 0.0);
        assertThat(response.actionScores()).extracting(s -> s.actionKey()).containsExactlyElementsOf(ACTIONS);
        assertThat(response.actionScores().get(0).value()).isCloseTo(-0.5, within(TOLERANCE));
        assertThat(response.actionScores().get(1).value()).isCloseTo(0.05, within(TOLERANCE));
        assertThat(response.actionScores().get(2).value()).isCloseTo(0.0, within(TOLERANCE));
        assertThat(response.chosenAction()).isEqualTo("MOVE_LEFT");

        assertThat(response.layers()).hasSize(2);
        TraceLayerDto input = response.layers().get(0);
        assertThat(input.index()).isZero();
        assertThat(input.kind()).isEqualTo(LayerKind.INPUT);
        assertThat(input.activation()).isEqualTo(Activation.LINEAR);
        assertThat(input.neurons()).extracting(TraceNeuronDto::key).containsExactlyElementsOf(BASE_KEYS);
        assertThat(input.neurons()).extracting(TraceNeuronDto::bias).containsOnly(0.0);
        assertThat(input.neurons()).extracting(TraceNeuronDto::weightedSum).containsExactly(1.0, 1.0, 0.0, 0.0);
        TraceLayerDto output = response.layers().get(1);
        assertThat(output.kind()).isEqualTo(LayerKind.OUTPUT);
        assertThat(output.neurons()).extracting(TraceNeuronDto::key).containsExactlyElementsOf(ACTIONS);
        assertThat(output.neurons().get(1).bias()).isEqualTo(0.05);
        assertThat(output.neurons().get(0).weightedSum()).isCloseTo(-0.5, within(TOLERANCE));

        assertThat(response.edges()).hasSize(12);
        TraceEdgeDto edge = response.edges().stream()
                .filter(e -> e.layer() == 0 && e.from() == 0 && e.to() == 0)
                .findFirst().orElseThrow();
        assertThat(edge.weight()).isEqualTo(-1.0);
        assertThat(edge.input()).isEqualTo(1.0);
        assertThat(edge.contribution()).isEqualTo(-1.0);

        TraceSourceDto source = new TraceSourceDto(UUID.fromString("00000000-0000-0000-0000-0000000000d1"), 4);
        assertThat(TraceAssembler.toResponse(model, x, trace, source).source()).isEqualTo(source);
        // red when the chosen action is always the first action key: MOVE_FORWARD instead of MOVE_LEFT
    }

    @Test
    @DisplayName("T15 reference hidden model, x=[0,0,1,0]: DENSE neuron 1 activation 0.7615941559557649 with no key; scores 0.4308 and -0.3808 with bias 0.05")
    void toResponse_hiddenModel_mapsDenseLayerAndBiasIndex() {
        ModelSnapshot model = new ModelSnapshot(MODEL_ID, 2, null, hiddenArchitecture(), referenceHidden(), "h");
        double[] x = {0, 0, 1, 0};
        DecisionTrace trace = new DenseNetwork().trace(model, x);

        DecisionTraceResponse response = TraceAssembler.toResponse(model, x, trace, null);

        assertThat(response.layers()).hasSize(3);
        TraceLayerDto dense = response.layers().get(1);
        assertThat(dense.kind()).isEqualTo(LayerKind.DENSE);
        assertThat(dense.activation()).isEqualTo(Activation.TANH);
        assertThat(dense.neurons()).extracting(TraceNeuronDto::key).containsOnlyNulls();
        assertThat(dense.neurons().get(1).activation()).isCloseTo(0.7615941559557649, within(TOLERANCE));
        assertThat(dense.neurons().get(1).weightedSum()).isCloseTo(1.0, within(TOLERANCE));
        assertThat(dense.neurons().get(1).bias()).isEqualTo(0.0);
        TraceLayerDto output = response.layers().get(2);
        assertThat(output.neurons().get(1).key()).isEqualTo("MOVE_LEFT");
        assertThat(output.neurons().get(1).bias()).isEqualTo(0.05);
        assertThat(output.neurons().get(1).activation()).isCloseTo(0.43079707797788245, within(TOLERANCE));
        assertThat(output.neurons().get(2).key()).isEqualTo("MOVE_RIGHT");
        assertThat(output.neurons().get(2).bias()).isEqualTo(0.0);
        assertThat(output.neurons().get(2).activation()).isCloseTo(-0.38079707797788245, within(TOLERANCE));
        assertThat(response.edges()).hasSize(8 + 6);
        assertThat(response.chosenAction()).isEqualTo("MOVE_LEFT");
        // red when the bias of layer k is read from biases[k] instead of biases[k - 1]
    }

    @Test
    @DisplayName("T16 checkObservation: 3 values for 4 inputs, wall_ahead = -1 are refused; bonus_side = -1 is accepted")
    void checkObservation_sizeAndPerKeyRange_areEnforced() {
        ModelArchitecture four = directArchitecture();
        List<String> sixKeys = List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right", "hazard_ahead", "bonus_side");
        ModelArchitecture six = FACTORY.architecture(sixKeys, ACTIONS, List.of());

        assertCode(() -> TraceAssembler.checkObservation(List.of(1.0, 0.0, 1.0), four, observationKeys()),
                ProblemCode.OBSERVATION_SIZE_MISMATCH);
        assertCode(() -> TraceAssembler.checkObservation(null, four, observationKeys()),
                ProblemCode.OBSERVATION_SIZE_MISMATCH);
        assertCode(() -> TraceAssembler.checkObservation(List.of(-1.0, 0.0, 0.0, 0.0), four, observationKeys()),
                ProblemCode.OBSERVATION_OUT_OF_RANGE);
        assertCode(() -> TraceAssembler.checkObservation(List.of(0.0, 1.5, 0.0, 0.0), four, observationKeys()),
                ProblemCode.OBSERVATION_OUT_OF_RANGE);
        assertCode(() -> TraceAssembler.checkObservation(List.of(0.0, 0.0, 0.0, 0.0, 0.0, 1.5), six, observationKeys()),
                ProblemCode.OBSERVATION_OUT_OF_RANGE);
        assertCode(() -> TraceAssembler.checkObservation(Arrays.asList(0.0, null, 0.0, 0.0), four, observationKeys()),
                ProblemCode.OBSERVATION_OUT_OF_RANGE);
        assertCode(() -> TraceAssembler.checkObservation(List.of(0.0, Double.NaN, 0.0, 0.0), four, observationKeys()),
                ProblemCode.OBSERVATION_OUT_OF_RANGE);

        double[] accepted = TraceAssembler.checkObservation(List.of(0.0, 1.0, 0.0, 1.0, 1.0, -1.0), six, observationKeys());
        assertThat(accepted).containsExactly(0.0, 1.0, 0.0, 1.0, 1.0, -1.0);
        assertThat(TraceAssembler.checkObservation(List.of(1.0, 0.0, 1.0, 0.0), four, observationKeys()))
                .containsExactly(1.0, 0.0, 1.0, 0.0);
        // red when every key may range from -1 to 1: wall_ahead = -1 is then accepted
    }
}
