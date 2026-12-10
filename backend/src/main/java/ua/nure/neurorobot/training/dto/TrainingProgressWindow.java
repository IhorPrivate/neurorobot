package ua.nure.neurorobot.training.dto;

/**
 * The episodes finished since the previous {@code training.progress} event ({@code window} of events.md).
 *
 * @param fromEpisode first episode of the window, 1-based
 * @param toEpisode   last episode of the window
 * @param meanReward  mean total reward of the window
 * @param successRate share of successful episodes, 0..1
 * @param meanSteps   mean steps per episode
 */
public record TrainingProgressWindow(int fromEpisode, int toEpisode, double meanReward, double successRate, double meanSteps) {
}
