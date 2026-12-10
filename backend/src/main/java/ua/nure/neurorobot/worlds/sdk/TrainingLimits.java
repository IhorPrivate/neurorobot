package ua.nure.neurorobot.worlds.sdk;

/**
 * Resource limits of one training job.
 *
 * @param maxEpisodesPerJob       upper bound of a pack's episodes
 * @param timeLimitMs             wall-clock budget of a job, pauses excluded
 * @param progressEveryEpisodes   a progress message is published after this many episodes
 * @param checkpointEveryEpisodes a checkpoint is stored after this many episodes
 */
public record TrainingLimits(int maxEpisodesPerJob, long timeLimitMs, int progressEveryEpisodes, int checkpointEveryEpisodes) {}
