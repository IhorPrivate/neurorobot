package ua.nure.neurorobot.ai;

import java.util.List;

/**
 * All parameters of a model. {@code weights.get(k)} connects layer k to layer k + 1; {@code biases.get(k)}
 * belongs to layer k + 1.
 */
public record ModelParameters(int schemaVersion, List<ParameterTensor> weights, List<double[]> biases) {}
