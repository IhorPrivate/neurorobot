package ua.nure.neurorobot.ai;

import java.util.function.BooleanSupplier;
import ua.nure.neurorobot.worlds.sdk.StrategyProfile;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;

/**
 * A learning algorithm behind one interface, so that DQN can be replaced or joined by others. Real learning:
 * the returned parameters are produced by the algorithm from experience, never scripted.
 */
public interface LearningAlgorithm {

    /** Registry key, for example {@code dqn-simple}. */
    String key();

    /**
     * Trains synchronously on the calling thread and returns when all episodes are done, the time limit is
     * reached or {@code stopRequested} becomes true (checked after every episode). Deterministic: the same
     * arguments give the same checkpoint. Resuming from a checkpoint gives the same result as an uninterrupted run.
     *
     * @param world         environment
     * @param stage         stage whose level is trained on
     * @param model         starting model (ignored when {@code resumeFrom} is given)
     * @param strategy      exploration schedule and reward multipliers
     * @param config        hyperparameters and limits
     * @param seed          seed of all randomness of the job
     * @param resumeFrom    checkpoint to continue from, or null
     * @param listener      progress callbacks
     * @param stopRequested polled after every episode
     * @return the last checkpoint; its {@code completedEpisodes} may be smaller than {@code config.episodes()}
     * @throws ArithmeticException when a parameter becomes NaN or infinite (the job fails, nothing is stored)
     */
    TrainingCheckpoint train(
            WorldAdapter world,
            int stage,
            ModelSnapshot model,
            StrategyProfile strategy,
            TrainingConfig config,
            long seed,
            TrainingCheckpoint resumeFrom,
            TrainingListener listener,
            BooleanSupplier stopRequested);
}
