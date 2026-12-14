package ua.nure.neurorobot.ai;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Converts the trainer state (target network, replay buffer, step counter) to and from JSON-compatible maps. */
final class TrainerStateCodec {

    private static final String FORMAT = "dqn-simple/1";

    private TrainerStateCodec() {}

    /** Encodes the state; keys are in a fixed order. */
    static Map<String, Object> encode(NetworkParams target, ReplayBuffer replay, long stepCount) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("format", FORMAT);
        out.put("stepCount", stepCount);
        List<Object> weights = new ArrayList<>();
        List<Object> biases = new ArrayList<>();
        for (int k = 0; k < target.w.length; k++) {
            weights.add(boxed(target.w[k]));
            biases.add(boxed(target.b[k]));
        }
        out.put("targetWeights", weights);
        out.put("targetBiases", biases);
        out.put("replayCapacity", replay.capacity());
        out.put("replayNext", replay.nextIndex());
        List<Object> slots = new ArrayList<>();
        for (int i = 0; i < replay.size(); i++) {
            Transition t = replay.get(i);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("s", boxed(t.state()));
            m.put("a", t.action());
            m.put("r", t.reward());
            m.put("s2", boxed(t.nextState()));
            m.put("t", t.terminal());
            slots.add(m);
        }
        out.put("replay", slots);
        return out;
    }

    /**
     * Decodes a state written by {@link #encode}.
     *
     * @throws IllegalArgumentException on a missing key, a wrong type, another format or shapes not matching
     */
    static DecodedTrainerState decode(Map<String, Object> state, ModelArchitecture arch) {
        try {
            if (!FORMAT.equals(state.get("format"))) {
                throw new IllegalArgumentException("unknown trainer state format");
            }
            long stepCount = num(state, "stepCount").longValue();
            if (stepCount < 0) {
                throw new IllegalArgumentException("stepCount must not be negative");
            }
            List<?> weights = list(state, "targetWeights");
            List<?> biases = list(state, "targetBiases");
            int layers = arch.layers().size() - 1;
            if (weights.size() != layers || biases.size() != layers) {
                throw new IllegalArgumentException("target network does not match the architecture");
            }
            List<ParameterTensor> tensors = new ArrayList<>();
            List<double[]> biasList = new ArrayList<>();
            for (int k = 0; k < layers; k++) {
                int rows = arch.layers().get(k + 1).units();
                int cols = arch.layers().get(k).units();
                double[] values = doubles(weights.get(k));
                double[] bias = doubles(biases.get(k));
                if (values.length != rows * cols || bias.length != rows) {
                    throw new IllegalArgumentException("target network does not match the architecture");
                }
                tensors.add(new ParameterTensor(rows, cols, values));
                biasList.add(bias);
            }
            NetworkParams target =
                    NetworkParams.of(arch, new ModelParameters(arch.schemaVersion(), List.copyOf(tensors), List.copyOf(biasList)));
            int capacity = num(state, "replayCapacity").intValue();
            int next = num(state, "replayNext").intValue();
            List<?> raw = list(state, "replay");
            int inputs = arch.layers().get(0).units();
            int outputs = arch.layers().get(arch.layers().size() - 1).units();
            List<Transition> slots = new ArrayList<>();
            for (Object o : raw) {
                if (!(o instanceof Map<?, ?> m)) {
                    throw new IllegalArgumentException("replay slot is not an object");
                }
                double[] s = doubles(m.get("s"));
                double[] s2 = doubles(m.get("s2"));
                int a = number(m.get("a")).intValue();
                double r = number(m.get("r")).doubleValue();
                if (!(m.get("t") instanceof Boolean terminal)) {
                    throw new IllegalArgumentException("replay slot flag is not a boolean");
                }
                if (s.length != inputs || s2.length != inputs || a < 0 || a >= outputs) {
                    throw new IllegalArgumentException("replay slot does not match the architecture");
                }
                slots.add(new Transition(s, a, r, s2, terminal));
            }
            return new DecodedTrainerState(target, ReplayBuffer.restore(capacity, next, slots), stepCount);
        } catch (ClassCastException | NullPointerException e) {
            throw new IllegalArgumentException("malformed trainer state", e);
        }
    }

    private static List<Double> boxed(double[] values) {
        List<Double> out = new ArrayList<>(values.length);
        for (double v : values) {
            out.add(v);
        }
        return out;
    }

    private static Number number(Object o) {
        if (o instanceof Number n) {
            if (!Double.isFinite(n.doubleValue())) {
                throw new IllegalArgumentException("number must be finite");
            }
            return n;
        }
        throw new IllegalArgumentException("number expected");
    }

    private static Number num(Map<String, Object> state, String key) {
        return number(state.get(key));
    }

    private static List<?> list(Map<String, Object> state, String key) {
        if (state.get(key) instanceof List<?> l) {
            return l;
        }
        throw new IllegalArgumentException("list expected at " + key);
    }

    private static double[] doubles(Object o) {
        if (!(o instanceof List<?> l)) {
            throw new IllegalArgumentException("list expected");
        }
        double[] out = new double[l.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = number(l.get(i)).doubleValue();
        }
        return out;
    }
}
