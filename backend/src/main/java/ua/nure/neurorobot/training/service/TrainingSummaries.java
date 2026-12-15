package ua.nure.neurorobot.training.service;

import java.util.List;
import ua.nure.neurorobot.training.dto.TrainingEpisodeDto;
import ua.nure.neurorobot.training.dto.TrainingProgressWindow;
import ua.nure.neurorobot.training.dto.TrainingSummaryDto;

/** Honest aggregates over episode results; pure functions. */
public final class TrainingSummaries {

    private TrainingSummaries() {
    }

    /**
     * Aggregate of the episodes done so far. The first and last quarter are the first and the last {@code ceil(n/4)} episodes.
     *
     * @param episodes episodes in episode order
     * @return the summary; every field is null when the list is empty
     */
    public static TrainingSummaryDto summary(List<TrainingEpisodeDto> episodes) {
        int n = episodes.size();
        if (n == 0) {
            return new TrainingSummaryDto(null, null, null, null, null);
        }
        int quarter = (n + 3) / 4;
        return new TrainingSummaryDto(
                meanReward(episodes),
                successRate(episodes),
                successRate(episodes.subList(0, quarter)),
                successRate(episodes.subList(n - quarter, n)),
                meanSteps(episodes));
    }

    /**
     * Aggregate of a non-empty slice, from its first to its last episode.
     *
     * @param episodes episodes in episode order, not empty
     * @throws IllegalArgumentException when the list is empty
     */
    public static TrainingProgressWindow window(List<TrainingEpisodeDto> episodes) {
        if (episodes.isEmpty()) {
            throw new IllegalArgumentException("a progress window needs at least one episode");
        }
        return new TrainingProgressWindow(
                episodes.get(0).episodeNo(),
                episodes.get(episodes.size() - 1).episodeNo(),
                meanReward(episodes),
                successRate(episodes),
                meanSteps(episodes));
    }

    private static double meanReward(List<TrainingEpisodeDto> episodes) {
        double sum = 0.0;
        for (TrainingEpisodeDto episode : episodes) {
            sum += episode.totalReward();
        }
        return sum / episodes.size();
    }

    private static double meanSteps(List<TrainingEpisodeDto> episodes) {
        double sum = 0.0;
        for (TrainingEpisodeDto episode : episodes) {
            sum += episode.steps();
        }
        return sum / episodes.size();
    }

    private static double successRate(List<TrainingEpisodeDto> episodes) {
        int successes = 0;
        for (TrainingEpisodeDto episode : episodes) {
            if (episode.success()) {
                successes++;
            }
        }
        return (double) successes / episodes.size();
    }
}
