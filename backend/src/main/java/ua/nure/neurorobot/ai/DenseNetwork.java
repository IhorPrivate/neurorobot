package ua.nure.neurorobot.ai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Inference of a dense feed-forward network. Stateless and thread-safe. */
public class DenseNetwork implements ModelInference {

    /** Creates the inference service. */
    public DenseNetwork() {
    }

    @Override
    public double[] predictQ(ModelSnapshot model, double[] features) {
        ForwardPass pass = NetworkParams.of(model.architecture(), model.parameters()).forward(features);
        return pass.a()[pass.a().length - 1].clone();
    }

    @Override
    public int chooseAction(double[] qValues, List<String> actionKeys, List<String> availableActions) {
        if (qValues.length != actionKeys.size()) {
            throw new IllegalArgumentException("expected " + actionKeys.size() + " Q-values, got " + qValues.length);
        }
        int best = -1;
        for (int i = 0; i < qValues.length; i++) {
            if (!availableActions.contains(actionKeys.get(i))) {
                continue;
            }
            if (best == -1 || qValues[i] > qValues[best]) {
                best = i;
            }
        }
        if (best == -1) {
            throw new IllegalArgumentException("no available action");
        }
        return best;
    }

    @Override
    public DecisionTrace trace(ModelSnapshot model, double[] features) {
        NetworkParams net = NetworkParams.of(model.architecture(), model.parameters());
        ForwardPass pass = net.forward(features);
        int layers = pass.a().length;
        List<double[]> sums = new ArrayList<>(layers);
        List<double[]> acts = new ArrayList<>(layers);
        for (int k = 0; k < layers; k++) {
            sums.add(pass.z()[k].clone());
            acts.add(pass.a()[k].clone());
        }
        List<TraceEdge> edges = new ArrayList<>();
        for (int k = 0; k < net.w.length; k++) {
            int cols = net.sizes[k];
            int rows = net.sizes[k + 1];
            for (int to = 0; to < rows; to++) {
                for (int from = 0; from < cols; from++) {
                    double weight = net.w[k][to * cols + from];
                    double input = pass.a()[k][from];
                    edges.add(new TraceEdge(k, from, to, weight, input, weight * input));
                }
            }
        }
        double[] q = Arrays.copyOf(pass.a()[layers - 1], pass.a()[layers - 1].length);
        int chosen = 0;
        for (int i = 1; i < q.length; i++) {
            if (q[i] > q[chosen]) {
                chosen = i;
            }
        }
        return new DecisionTrace(List.copyOf(sums), List.copyOf(acts), List.copyOf(edges), q, chosen);
    }
}
