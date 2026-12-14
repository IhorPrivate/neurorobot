package ua.nure.neurorobot.training;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.training.dto.TrainingEpisodeDto;

/** Rows I13 and I27: a restart in the middle of a job. */
class TrainingRecoveryIT extends AbstractTrainingIT {

    // red when recoverAtStartup leaves RUNNING rows (the job is never requeued) or the stale worker overwrites the new run
    @Test
    @DisplayName("I13 restart at episode 13 with checkpoint 10: QUEUED, a second worker finishes 10 to 30 equal to the reference; the stale worker writes nothing")
    void I13_restart() throws Exception {
        Sess session = newSession();
        Player player = join(session, "Ada");
        start(session);
        TrainingGate.Hold hold = gate.holdAt(13);
        UUID jobId = startJobId(player, DEMO, EXPLORER);
        await("the first worker is held at episode 13", () -> hold.arrivals() >= 1);
        assertThat(completedEpisodes(jobId)).isEqualTo(10);
        assertThat(episodeRows(jobId)).hasSize(10);

        int requeued = jobStore.recoverAtStartup();

        assertThat(requeued).isGreaterThanOrEqualTo(1);
        awaitStatus(jobId, "COMPLETED");
        assertThat(completedEpisodes(jobId)).isEqualTo(30);

        hold.letAll();
        await("the stale worker has ended", () -> gate.finishedCalls() >= 2);

        assertThat(jobStatus(jobId)).isEqualTo("COMPLETED");
        assertThat(completedEpisodes(jobId)).isEqualTo(30);
        Reference reference = reference(jobId, player);
        assertSameValues(outputParameters(jobId, player), reference.checkpoint().parameters());
        java.util.List<TrainingEpisodeDto> stored = storedEpisodes(jobId);
        assertThat(stored).hasSize(30);
        assertThat(stored).isEqualTo(reference.episodes());
        assertThat(countModels(player, "TRAINED")).isEqualTo(1L);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM training_episode_summaries WHERE job_id = ?", Long.class, jobId))
                .isEqualTo(30L);
    }

    // red when recoverAtStartup does not delete the rows beyond the checkpoint: the second run collides with row 12 at checkpoint 20
    @Test
    @DisplayName("I27 recoverAtStartup deletes a real episode row beyond the checkpoint and keeps rows 1..10; the second run ends with rows 1..30 once")
    void I27_deleteAfter() throws Exception {
        Sess session = newSession();
        Player player = join(session, "Ada");
        start(session);
        TrainingGate.Hold hold = gate.holdAt(13);
        UUID jobId = startJobId(player, DEMO, EXPLORER);
        await("the run is held at episode 13", () -> hold.arrivals() >= 1);
        assertThat(episodeRows(jobId)).hasSize(10);
        jdbc.update("INSERT INTO training_episode_summaries (job_id, episode_no, total_reward, steps, success) VALUES (?, 12, 1.5, 7, true)",
                jobId);
        assertThat(episodeRows(jobId)).hasSize(11);

        jobStore.recoverAtStartup();

        assertThat(episodeRows(jobId)).extracting(row -> ((Number) row.get("episode_no")).intValue())
                .containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);
        awaitStatus(jobId, "COMPLETED");
        hold.letAll();
        await("the stale worker has ended", () -> gate.finishedCalls() >= 2);

        Reference reference = reference(jobId, player);
        assertThat(episodeRows(jobId)).hasSize(30);
        assertThat(storedEpisodes(jobId)).isEqualTo(reference.episodes());
    }
}
