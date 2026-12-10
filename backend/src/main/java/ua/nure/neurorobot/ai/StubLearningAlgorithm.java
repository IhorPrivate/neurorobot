package ua.nure.neurorobot.ai;

import java.util.function.BooleanSupplier;
import ua.nure.neurorobot.worlds.sdk.StrategyProfile;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;

/**
 * Skeleton stand-in for {@link LearningAlgorithm} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/02-ai-core} deletes this class in the commit that adds the real implementation.
 */
public class StubLearningAlgorithm implements LearningAlgorithm {

    @Override
    public String key() {
        throw new UnsupportedOperationException("LearningAlgorithm.key is not implemented yet (feature/02-ai-core)");
    }

    @Override
    public TrainingCheckpoint train(WorldAdapter world, int stage, ModelSnapshot model, StrategyProfile strategy, TrainingConfig config, long seed, TrainingCheckpoint resumeFrom, TrainingListener listener, BooleanSupplier stopRequested) {
        throw new UnsupportedOperationException("LearningAlgorithm.train is not implemented yet (feature/02-ai-core)");
    }
}
