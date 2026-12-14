package ua.nure.neurorobot.training.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.ai.TrainingConfig;
import ua.nure.neurorobot.realtime.service.Audience;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.training.dto.TrainingEpisodeDto;
import ua.nure.neurorobot.training.dto.TrainingJobStatus;
import ua.nure.neurorobot.training.dto.TrainingProgressData;

/** Row U24: the broker load of progress events. */
class ProgressThrottleTest {

    private final UUID participantId = UUID.randomUUID();
    private final UUID jobId = UUID.randomUUID();
    private final AtomicLong now = new AtomicLong();

    private static TrainingEpisodeDto episode(int no) {
        return new TrainingEpisodeDto(no, no * 0.5, 10, no % 2 == 0);
    }

    @Test
    @DisplayName("U24 an event after 5 episodes and 250 ms; fast episodes merge into one window; status events have no window; nothing after close")
    void U24_throttle() {
        // red when the window is built from the last 5 episodes only: the merged window would start at 11, not 6
        ProgressThrottle throttle = new ProgressThrottle(participantId, jobId, 30, 5, 250L, now::get, List.of(), null);

        for (int no = 1; no <= 4; no++) {
            assertThat(throttle.offer(episode(no), 1.0 - no * 0.1)).isEmpty();
        }
        Optional<TrainingProgressData> first = throttle.offer(episode(5), 0.5);
        assertThat(first).isPresent();
        assertThat(first.get().status()).isEqualTo(TrainingJobStatus.RUNNING);
        assertThat(first.get().window().fromEpisode()).isEqualTo(1);
        assertThat(first.get().window().toEpisode()).isEqualTo(5);
        assertThat(first.get().completedEpisodes()).isEqualTo(5);
        assertThat(first.get().requestedEpisodes()).isEqualTo(30);
        assertThat(first.get().epsilon()).isEqualTo(0.5);
        assertThat(first.get().participantId()).isEqualTo(participantId);
        assertThat(first.get().jobId()).isEqualTo(jobId);
        assertThat(first.get().summary().successRate()).isCloseTo(0.4, within(1e-12));

        now.set(100);
        for (int no = 6; no <= 14; no++) {
            assertThat(throttle.offer(episode(no), 0.4)).as("episode " + no + " is too soon").isEmpty();
        }
        now.set(250);
        Optional<TrainingProgressData> merged = throttle.offer(episode(15), 0.3);
        assertThat(merged).isPresent();
        assertThat(merged.get().window().fromEpisode()).isEqualTo(6);
        assertThat(merged.get().window().toEpisode()).isEqualTo(15);
        assertThat(merged.get().completedEpisodes()).isEqualTo(15);
        assertThat(merged.get().epsilon()).isEqualTo(0.3);

        TrainingProgressData paused = throttle.status(TrainingJobStatus.PAUSED);
        assertThat(paused.status()).isEqualTo(TrainingJobStatus.PAUSED);
        assertThat(paused.window()).isNull();
        assertThat(paused.completedEpisodes()).isEqualTo(15);

        throttle.close();
        now.set(10_000);
        for (int no = 16; no <= 25; no++) {
            assertThat(throttle.offer(episode(no), 0.2)).isEmpty();
        }
    }

    @Test
    @DisplayName("U24 a throttle that resumes counts the stored episodes, keeps the stored epsilon, and wraps a message for player and admin")
    void U24_resumedThrottle_statusAndMessage() {
        // red when the earlier episodes or the stored epsilon are ignored
        ProgressThrottle throttle = new ProgressThrottle(participantId, jobId, 30, 5, 0L, now::get,
                List.of(episode(1), episode(2), episode(3)), 0.77);

        TrainingProgressData status = throttle.status(TrainingJobStatus.QUEUED);
        assertThat(status.completedEpisodes()).isEqualTo(3);
        assertThat(status.epsilon()).isEqualTo(0.77);
        assertThat(status.summary().meanSteps()).isEqualTo(10.0);

        RealtimeMessage message = ProgressThrottle.message(UUID.fromString("00000000-0000-0000-0000-000000000042"), status);
        assertThat(message.type()).isEqualTo("training.progress");
        assertThat(message.audiences()).isEqualTo(EnumSet.of(Audience.PLAYER, Audience.ADMIN));
        assertThat(message.participantId()).isEqualTo(participantId);
        assertThat(message.data()).isSameAs(status);

        ProgressThrottle none = new ProgressThrottle(participantId, jobId, 30, 0, 0L, now::get, List.of(), null);
        assertThat(none.status(TrainingJobStatus.QUEUED).completedEpisodes()).isZero();
        assertThat(none.status(TrainingJobStatus.QUEUED).epsilon()).isNull();
        assertThat(none.status(TrainingJobStatus.QUEUED).summary().meanReward()).isNull();
        // everyEpisodes below 1 is treated as 1
        assertThat(none.offer(episode(1), 0.9)).isPresent();
    }

    @Test
    @DisplayName("U24 epsilonAfter follows the trainer's schedule and is null before the first episode")
    void U24_epsilonAfter() {
        // red when the schedule uses the completed count instead of the index of the last episode
        TrainingConfig config = new TrainingConfig(10, 30, 0.05, 0.9, 1.0, 0.0, 0.5, 2000, 16, 50, 32, 1.0, 1.0, 2, 10, 20_000L);

        assertThat(ProgressThrottle.epsilonAfter(config, 0)).isNull();
        assertThat(ProgressThrottle.epsilonAfter(config, 1)).isEqualTo(1.0);
        assertThat(ProgressThrottle.epsilonAfter(config, 3)).isCloseTo(0.6, within(1e-12));
        assertThat(ProgressThrottle.epsilonAfter(config, 10)).isEqualTo(0.0);
    }
}
