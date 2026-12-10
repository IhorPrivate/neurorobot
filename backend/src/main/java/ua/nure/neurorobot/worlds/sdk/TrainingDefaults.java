package ua.nure.neurorobot.worlds.sdk;

/**
 * Hyperparameters the learning algorithm starts from, per world.
 *
 * @param algorithmKey          key of the {@code LearningAlgorithm} to use, for example {@code dqn-simple}
 * @param learningRate          gradient step size
 * @param gamma                 discount factor, 0..1
 * @param replayCapacity        experience buffer size in transitions
 * @param batchSize             transitions per gradient step
 * @param targetSyncEvery       environment steps between copies of the online network to the target network
 * @param learnStartTransitions transitions collected before the first gradient step
 * @param huberDelta            threshold of the Huber loss
 * @param parameterClip         every weight and bias is clamped to [-parameterClip, parameterClip] after each update
 * @param initWeightRange       initial weights are uniform in [-initWeightRange, initWeightRange]; initial biases are 0
 * @param randomStartEvery      every n-th training episode starts from a random free pose, the others from the level start; 0: never
 */
public record TrainingDefaults(
        String algorithmKey,
        double learningRate,
        double gamma,
        int replayCapacity,
        int batchSize,
        int targetSyncEvery,
        int learnStartTransitions,
        double huberDelta,
        double parameterClip,
        double initWeightRange,
        int randomStartEvery) {}
