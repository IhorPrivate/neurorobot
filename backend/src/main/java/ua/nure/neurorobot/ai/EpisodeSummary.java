package ua.nure.neurorobot.ai;

/** Result of one training episode. */
public record EpisodeSummary(int episodeNo, double totalReward, int steps, boolean success, double epsilon) {}
