package ua.nure.neurorobot.ai;

import java.util.List;

/**
 * Skeleton stand-in for {@link ModelFactory} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/02-ai-core} deletes this class in the commit that adds the real implementation.
 */
public class StubModelFactory implements ModelFactory {

    @Override
    public ModelArchitecture architecture(List<String> observationKeys, List<String> actionKeys, List<Integer> hiddenLayerSizes) {
        throw new UnsupportedOperationException("ModelFactory.architecture is not implemented yet (feature/02-ai-core)");
    }

    @Override
    public ModelParameters initialise(ModelArchitecture architecture, long seed, double range) {
        throw new UnsupportedOperationException("ModelFactory.initialise is not implemented yet (feature/02-ai-core)");
    }

    @Override
    public ModelParameters extendInputs(ModelArchitecture from, ModelParameters parameters, ModelArchitecture to) {
        throw new UnsupportedOperationException("ModelFactory.extendInputs is not implemented yet (feature/02-ai-core)");
    }
}
