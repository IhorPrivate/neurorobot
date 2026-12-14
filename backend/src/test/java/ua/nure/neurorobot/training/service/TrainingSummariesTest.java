package ua.nure.neurorobot.training.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.training.dto.TrainingEpisodeDto;
import ua.nure.neurorobot.training.dto.TrainingProgressWindow;
import ua.nure.neurorobot.training.dto.TrainingSummaryDto;

/** Row U12: the chart numbers. */
class TrainingSummariesTest {

    private static List<TrainingEpisodeDto> episodes(int n, int firstNo, boolean... successes) {
        List<TrainingEpisodeDto> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            out.add(new TrainingEpisodeDto(firstNo + i, (double) i, 10 + i, successes[i % successes.length]));
        }
        return out;
    }

    @Test
    @DisplayName("U12 nulls at 0 episodes; quarters are the first and last ceil(n/4); the window spans the given list")
    void U12_summaryAndWindow() {
        // red when floor is used instead of ceil for the quarter size
        TrainingSummaryDto empty = TrainingSummaries.summary(List.of());
        assertThat(empty).isEqualTo(new TrainingSummaryDto(null, null, null, null, null));

        // 10 episodes: quarter = ceil(10/4) = 3; successes only at episodes 1, 2, 3 and 9, 10
        List<TrainingEpisodeDto> ten = new ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            ten.add(new TrainingEpisodeDto(i, i * 1.0, i, i <= 3 || i >= 9));
        }
        TrainingSummaryDto summary = TrainingSummaries.summary(ten);
        assertThat(summary.meanReward()).isCloseTo(5.5, within(1e-12));
        assertThat(summary.meanSteps()).isCloseTo(5.5, within(1e-12));
        assertThat(summary.successRate()).isCloseTo(0.5, within(1e-12));
        assertThat(summary.firstQuarterSuccessRate()).isCloseTo(1.0, within(1e-12));
        assertThat(summary.lastQuarterSuccessRate()).isCloseTo(2.0 / 3.0, within(1e-12));

        // 4 episodes: quarter = 1
        TrainingSummaryDto four = TrainingSummaries.summary(episodes(4, 1, true, false, false, false));
        assertThat(four.firstQuarterSuccessRate()).isEqualTo(1.0);
        assertThat(four.lastQuarterSuccessRate()).isEqualTo(0.0);

        TrainingProgressWindow window = TrainingSummaries.window(episodes(5, 11, true, false));
        assertThat(window.fromEpisode()).isEqualTo(11);
        assertThat(window.toEpisode()).isEqualTo(15);
        assertThat(window.meanReward()).isCloseTo(2.0, within(1e-12));
        assertThat(window.successRate()).isCloseTo(0.6, within(1e-12));
        assertThat(window.meanSteps()).isCloseTo(12.0, within(1e-12));
        assertThatThrownBy(() -> TrainingSummaries.window(List.of())).isInstanceOf(IllegalArgumentException.class);
    }
}
