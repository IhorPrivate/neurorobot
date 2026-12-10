package ua.nure.neurorobot.ai;

import java.util.List;

/**
 * Skeleton stand-in for {@link ModelInference} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/02-ai-core} deletes this class in the commit that adds the real implementation.
 */
public class StubModelInference implements ModelInference {

    @Override
    public double[] predictQ(ModelSnapshot model, double[] features) {
        throw new UnsupportedOperationException("ModelInference.predictQ is not implemented yet (feature/02-ai-core)");
    }

    @Override
    public int chooseAction(double[] qValues, List<String> actionKeys, List<String> availableActions) {
        throw new UnsupportedOperationException("ModelInference.chooseAction is not implemented yet (feature/02-ai-core)");
    }

    @Override
    public DecisionTrace trace(ModelSnapshot model, double[] features) {
        throw new UnsupportedOperationException("ModelInference.trace is not implemented yet (feature/02-ai-core)");
    }
}
