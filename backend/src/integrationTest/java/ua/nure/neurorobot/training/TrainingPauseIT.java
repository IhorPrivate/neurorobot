package ua.nure.neurorobot.training;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.training.dto.TrainingProgressData;

/** Rows I11 and I12: a pause stops the job with a checkpoint and the resume continues it as if nothing happened. */
class TrainingPauseIT extends AbstractTrainingIT {

    private static List<TrainingProgressData> progress(List<RealtimeMessage> messages, UUID jobId) {
        return messages.stream().map(m -> (TrainingProgressData) m.data()).filter(d -> d.jobId().equals(jobId)).toList();
    }

    // red when the stop supplier ignores PAUSE: the job runs on to 30 episodes instead of settling PAUSED at 7
    @Test
    @DisplayName("I11 pause at episode 7: PAUSED with checkpoint 7 = completed_episodes = 7 rows; one PAUSED progress with no window; nothing more while paused")
    void I11_pause() throws Exception {
        Sess session = newSession();
        Player player = join(session, "Ada");
        start(session);
        TrainingGate.Hold hold = gate.holdAt(7);
        UUID jobId = startJobId(player, DEMO, EXPLORER);
        await("the job is held at episode 7", () -> hold.arrivals() >= 1);

        pauseSession(session);
        hold.letAll();
        awaitStatus(jobId, "PAUSED");

        assertThat(completedEpisodes(jobId)).isEqualTo(7);
        assertThat(episodeRows(jobId)).hasSize(7);
        assertThat(jobRepository.findById(jobId).orElseThrow().getCheckpoint().completedEpisodes()).isEqualTo(7);
        assertThat(activeJob(player)).isEqualTo(jobId);
        List<TrainingProgressData> events = progress(published(session.id(), "training.progress"), jobId);
        List<TrainingProgressData> pausedEvents = events.stream().filter(d -> d.status().name().equals("PAUSED")).toList();
        assertThat(pausedEvents).hasSize(1);
        assertThat(pausedEvents.get(0).window()).isNull();
        assertThat(pausedEvents.get(0).completedEpisodes()).isEqualTo(7);
        assertThat(events.stream().filter(d -> d.window() != null).mapToInt(d -> d.window().toEpisode()).max().orElse(0))
                .isLessThanOrEqualTo(7);

        // one idle poll of the pool (1 s) passes: nothing is claimed and nothing is published
        int messages = published(session.id(), "training.").size();
        LockSupport.parkNanos(1_300_000_000L);
        assertThat(jobStatus(jobId)).isEqualTo("PAUSED");
        assertThat(published(session.id(), "training.")).hasSize(messages);
        assertThat(completedEpisodes(jobId)).isEqualTo(7);
    }

    // red when the resume starts from the input model instead of the checkpoint: the parameters or the episode rows differ from the reference
    @Test
    @DisplayName("I12 pause at 7 and resume: QUEUED, RUNNING, COMPLETED; the TRAINED parameters and the 30 rows equal an uninterrupted reference run")
    void I12_resumeEqualsUninterrupted() throws Exception {
        Sess session = newSession();
        Player player = join(session, "Ada");
        start(session);
        TrainingGate.Hold hold = gate.holdAt(7);
        UUID jobId = startJobId(player, DEMO, EXPLORER);
        await("the job is held at episode 7", () -> hold.arrivals() >= 1);
        pauseSession(session);
        hold.letAll();
        awaitStatus(jobId, "PAUSED");

        resumeSession(session);
        awaitStatus(jobId, "COMPLETED");

        List<String> statuses = progress(published(session.id(), "training.progress"), jobId).stream()
                .filter(d -> d.window() == null).map(d -> d.status().name()).toList();
        assertThat(statuses).containsSubsequence("RUNNING", "PAUSED", "QUEUED", "RUNNING");
        assertThat(completedEpisodes(jobId)).isEqualTo(30);

        Reference reference = reference(jobId, player);
        assertSameValues(outputParameters(jobId, player), reference.checkpoint().parameters());
        List<ua.nure.neurorobot.training.dto.TrainingEpisodeDto> stored = storedEpisodes(jobId);
        assertThat(stored).hasSize(30);
        assertThat(stored).isEqualTo(reference.episodes());
        assertThat(countModels(player, "TRAINED")).isEqualTo(1L);
    }
}
