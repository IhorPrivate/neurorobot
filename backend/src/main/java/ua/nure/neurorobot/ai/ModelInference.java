package ua.nure.neurorobot.ai;

import java.util.List;

/** Inference of a dense network. The same code serves scored runs, training and "show the math". */
public interface ModelInference {

    /** Q(s, a) for every action, in action-key order. */
    double[] predictQ(ModelSnapshot model, double[] features);

    /**
     * Greedy choice among the available actions: the largest Q-value; ties go to the action that comes first in
     * {@code actionKeys}.
     *
     * @return index into {@code actionKeys}
     */
    int chooseAction(double[] qValues, List<String> actionKeys, List<String> availableActions);

    /** Forward pass with every intermediate number. */
    DecisionTrace trace(ModelSnapshot model, double[] features);
}
