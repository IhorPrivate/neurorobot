package ua.nure.neurorobot.models.service;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import ua.nure.neurorobot.ai.DecisionTrace;
import ua.nure.neurorobot.ai.LayerSpec;
import ua.nure.neurorobot.ai.ModelArchitecture;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.ai.TraceEdge;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.models.dto.ActionScoreDto;
import ua.nure.neurorobot.models.dto.DecisionTraceResponse;
import ua.nure.neurorobot.models.dto.TraceEdgeDto;
import ua.nure.neurorobot.models.dto.TraceLayerDto;
import ua.nure.neurorobot.models.dto.TraceNeuronDto;
import ua.nure.neurorobot.models.dto.TraceSourceDto;
import ua.nure.neurorobot.worlds.sdk.ObservationKey;

/** Validates a static observation and shapes a forward pass into the REST response. */
final class TraceAssembler {

    private TraceAssembler() {
    }

    /**
     * Checks a caller-supplied observation against the model and the world manifest.
     *
     * @return the observation as an array, in the model's key order
     * @throws ApiException OBSERVATION_SIZE_MISMATCH or OBSERVATION_OUT_OF_RANGE
     */
    static double[] checkObservation(List<Double> observation, ModelArchitecture a, List<ObservationKey> manifestKeys) {
        List<String> keys = a.observationKeys();
        if (observation == null || observation.size() != keys.size()) {
            throw new ApiException(ProblemCode.OBSERVATION_SIZE_MISMATCH,
                    "the observation must have " + keys.size() + " values");
        }
        double[] x = new double[keys.size()];
        for (int i = 0; i < x.length; i++) {
            Double v = observation.get(i);
            ObservationKey key = find(manifestKeys, keys.get(i));
            if (v == null || Double.isNaN(v) || (key != null && (v < key.min() || v > key.max()))) {
                throw new ApiException(ProblemCode.OBSERVATION_OUT_OF_RANGE,
                        "the value of " + keys.get(i) + " is outside its range");
            }
            x[i] = v;
        }
        return x;
    }

    /** Builds the response of one real forward pass. */
    static DecisionTraceResponse toResponse(ModelSnapshot m, double[] x, DecisionTrace t, @Nullable TraceSourceDto source) {
        ModelArchitecture a = m.architecture();
        List<TraceLayerDto> layers = new ArrayList<>();
        for (int k = 0; k < a.layers().size(); k++) {
            LayerSpec spec = a.layers().get(k);
            List<TraceNeuronDto> neurons = new ArrayList<>();
            for (int i = 0; i < spec.units(); i++) {
                String key = switch (spec.kind()) {
                    case INPUT -> a.observationKeys().get(i);
                    case OUTPUT -> a.actionKeys().get(i);
                    case DENSE -> null;
                };
                double bias = k == 0 ? 0.0 : m.parameters().biases().get(k - 1)[i];
                neurons.add(new TraceNeuronDto(i, key, t.weightedSums().get(k)[i], bias, t.activations().get(k)[i]));
            }
            layers.add(new TraceLayerDto(k, spec.kind(), spec.activation(), List.copyOf(neurons)));
        }
        List<TraceEdgeDto> edges = new ArrayList<>();
        for (TraceEdge e : t.edges()) {
            edges.add(new TraceEdgeDto(e.layer(), e.from(), e.to(), e.weight(), e.input(), e.contribution()));
        }
        List<ActionScoreDto> scores = new ArrayList<>();
        for (int i = 0; i < a.actionKeys().size(); i++) {
            scores.add(new ActionScoreDto(a.actionKeys().get(i), t.qValues()[i]));
        }
        List<Double> observation = new ArrayList<>();
        for (double v : x) {
            observation.add(v);
        }
        return new DecisionTraceResponse(m.id(), m.revision(), source, List.copyOf(a.observationKeys()),
                List.copyOf(observation), List.copyOf(layers), List.copyOf(edges), List.copyOf(scores),
                a.actionKeys().get(t.chosenAction()));
    }

    private static @Nullable ObservationKey find(List<ObservationKey> keys, String name) {
        for (ObservationKey k : keys) {
            if (k.key().equals(name)) {
                return k;
            }
        }
        return null;
    }
}
