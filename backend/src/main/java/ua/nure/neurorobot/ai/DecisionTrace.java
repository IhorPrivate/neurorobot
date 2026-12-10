package ua.nure.neurorobot.ai;

import java.util.List;

/**
 * A complete forward pass for one input vector.
 *
 * @param weightedSums per layer, per neuron: sum of contributions plus bias (layer 0: the input value)
 * @param activations  per layer, per neuron: activation function applied to the weighted sum
 * @param edges        every edge with its contribution
 * @param qValues      output of the last layer, one value per action key
 * @param chosenAction index of the largest Q-value; ties go to the lowest index
 */
public record DecisionTrace(
        List<double[]> weightedSums, List<double[]> activations, List<TraceEdge> edges, double[] qValues, int chosenAction) {}
