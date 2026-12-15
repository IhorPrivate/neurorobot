package ua.nure.neurorobot.ai;

/**
 * Everything one training job needs. Field names follow the specification's TrainingConfig.
 *
 * @param episodes              episodes to run
 * @param maxStepsPerEpisode    the level's tick limit
 * @param learningRate          gradient step size
 * @param gamma                 discount factor
 * @param epsilonStart          exploration rate of the first episode
 * @param epsilonEnd            exploration rate after the decay
 * @param epsilonDecayFraction  share of the episodes over which epsilon falls linearly
 * @param replayCapacity        experience buffer size
 * @param batchSize             transitions per gradient step
 * @param targetSyncEvery       steps between target-network copies
 * @param learnStartTransitions transitions collected before learning starts
 * @param huberDelta            Huber loss threshold
 * @param parameterClip         clamp of every parameter after an update
 * @param randomStartEvery      every n-th episode starts from a random pose; 0: never
 * @param checkpointEveryEpisodes a checkpoint is reported after this many episodes
 * @param timeLimitMs           wall-clock budget; the job ends with the episodes done when it is used up
 */
public record TrainingConfig(
        int episodes,
        int maxStepsPerEpisode,
        double learningRate,
        double gamma,
        double epsilonStart,
        double epsilonEnd,
        double epsilonDecayFraction,
        int replayCapacity,
        int batchSize,
        int targetSyncEvery,
        int learnStartTransitions,
        double huberDelta,
        double parameterClip,
        int randomStartEvery,
        int checkpointEveryEpisodes,
        long timeLimitMs) {}
