package ua.nure.neurorobot.ai;

import java.util.List;

/** Creates and reshapes models deterministically. */
public interface ModelFactory {

    /** Topology from keys and hidden-layer sizes (TANH hidden layers, LINEAR output). */
    ModelArchitecture architecture(List<String> observationKeys, List<String> actionKeys, List<Integer> hiddenLayerSizes);

    /** Seeded initial parameters: weights uniform in [-range, range], biases 0. */
    ModelParameters initialise(ModelArchitecture architecture, long seed, double range);

    /**
     * Parameters for a topology that reads more inputs than before. Existing weights keep their values; the
     * weights of every new input are 0, so behaviour is unchanged until training or a manual edit.
     */
    ModelParameters extendInputs(ModelArchitecture from, ModelParameters parameters, ModelArchitecture to);
}
