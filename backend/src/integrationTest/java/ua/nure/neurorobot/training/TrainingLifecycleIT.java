package ua.nure.neurorobot.training;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.models.dto.ModelUpdatedData;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.training.dto.TrainingFinishedData;

/** Rows I07 to I09: a completed job and what it leaves behind. */
class TrainingLifecycleIT extends AbstractTrainingIT {

    // red when output_model_id is not set, the parent is wrong, the current model is not moved or the version is not bumped
    @Test
    @DisplayName("I07 COMPLETED: TRAINED version with parent = input, current = output, parameters = the reference run, version + 1, TrainingQuery shows lastFinished")
    void I07_completed() throws Exception {
        Sess session = newSession();
        Player player = join(session, "Ada");
        start(session);
        TrainingGate.Hold hold = gate.holdAt(1);
        UUID jobId = startJobId(player, DEMO, EXPLORER);
        await("the job is held", () -> hold.arrivals() >= 1);
        UUID input = (UUID) jobRow(jobId).get("input_model_id");
        long versionRunning = stateVersionInDb(player);
        assertThat(activeJob(player)).isEqualTo(jobId);
        assertThat(query.active(player.id()).orElseThrow().id()).isEqualTo(jobId);
        Json running = snapshot(player);
        assertThat(running.get("activeTraining").get("id").uuid()).as(running.toString()).isEqualTo(jobId);
        assertThat(running.get("lastTraining").isNull()).isTrue();
        assertThat(dashboardRow(session, player).get("activeTrainingJobId").uuid()).isEqualTo(jobId);

        hold.letAll();
        awaitStatus(jobId, "COMPLETED");

        Map<String, Object> job = jobRow(jobId);
        UUID output = (UUID) job.get("output_model_id");
        assertThat(output).isNotNull();
        assertThat(job.get("error_code")).isNull();
        Map<String, Object> model = jdbc.queryForMap("SELECT origin, parent_model_id FROM model_versions WHERE id = ?", output);
        assertThat(model.get("origin")).isEqualTo("TRAINED");
        assertThat(model.get("parent_model_id")).isEqualTo(input);
        assertThat(currentModel(player)).isEqualTo(output);
        assertThat(activeJob(player)).isNull();
        assertThat(stateVersionInDb(player)).isEqualTo(versionRunning + 1);
        // review R1-05: the trainer state is cleared when the job turns final, so the reference run is the comparison
        assertSameValues(outputParameters(jobId, player), reference(jobId, player).checkpoint().parameters());
        assertThat(jdbc.queryForObject("SELECT checkpoint IS NULL FROM training_jobs WHERE id = ?", Boolean.class, jobId)).isTrue();

        assertThat(query.active(player.id())).isEmpty();
        var last = query.lastFinished(player.id()).orElseThrow();
        assertThat(last.id()).isEqualTo(jobId);
        assertThat(last.status().name()).isEqualTo("COMPLETED");
        assertThat(last.outputModelId()).isEqualTo(output);

        // the routes of feature 12: the snapshot and the dashboard show the same facts as the query port
        Json snap = snapshot(player);
        assertThat(snap.get("activeTraining").isNull()).as(snap.toString()).isTrue();
        assertThat(snap.get("lastTraining").get("id").uuid()).isEqualTo(jobId);
        assertThat(snap.get("lastTraining").get("status").text()).isEqualTo("COMPLETED");
        assertThat(snap.get("lastTraining").get("outputModelId").uuid()).isEqualTo(output);
        Json row = dashboardRow(session, player);
        assertThat(row.get("activeTrainingJobId").isNull()).as(row.toString()).isTrue();
        assertThat(row.get("lastStrategy").text()).isEqualTo("EXPLORER");
    }

    private Json snapshot(Player player) throws Exception {
        var response = playerGet(player, "/api/v1/player/me/snapshot");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return json(response.body());
    }

    private Json dashboardRow(Sess session, Player player) throws Exception {
        var response = adminGet(admin, SESSIONS + "/" + session.id() + "/dashboard");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        Json participants = json(response.body()).get("participants");
        for (int i = 0; i < participants.size(); i++) {
            if (participants.at(i).get("participant").get("participantId").uuid().equals(player.id())) {
                return participants.at(i);
            }
        }
        throw new AssertionError("no dashboard row for " + player.id());
    }

    // red when training.finished is published before appendTrained, the versions differ, a journal row is missing or a payload carries weights
    @Test
    @DisplayName("I08 model.updated comes before training.finished with the same stateVersion; journal rows; no weights in any training payload")
    void I08_eventsAndJournal() throws Exception {
        Sess session = newSession();
        Player player = join(session, "Ada");
        start(session);
        long modelCreatedBefore = journalTypes(player).stream().filter("model_created"::equals).count();

        UUID jobId = startJobId(player, DEMO, EXPLORER);
        awaitStatus(jobId, "COMPLETED");

        List<RealtimeMessage> all = published(session.id(), "").stream()
                .filter(m -> m.type().equals("model.updated") || m.type().equals("training.finished")).toList();
        int updated = -1;
        int finished = -1;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).type().equals("model.updated") && updated < 0) {
                updated = i;
            }
            if (all.get(i).type().equals("training.finished")) {
                finished = i;
            }
        }
        assertThat(updated).as("model.updated index").isGreaterThanOrEqualTo(0);
        assertThat(finished).as("training.finished index").isGreaterThan(updated);
        long modelVersion = ((ModelUpdatedData) all.get(updated).data()).stateVersion();
        long finishedVersion = ((TrainingFinishedData) all.get(finished).data()).stateVersion();
        assertThat(finishedVersion).isEqualTo(modelVersion);
        assertThat(finishedVersion).isEqualTo(stateVersionInDb(player));

        List<String> journal = journalTypes(player);
        assertThat(journal).contains("training_started", "training_completed");
        assertThat(journal.stream().filter("model_created"::equals).count()).isEqualTo(modelCreatedBefore + 1);
        for (RealtimeMessage message : published(session.id(), "training.")) {
            String payload = mapper.writeValueAsString(message.data()).toLowerCase();
            assertThat(payload).as(message.type()).doesNotContain("\"parameters\"", "\"weights\"", "\"biases\"", "\"checkpoint\"", "trainerstate");
        }
    }

    // red when an early end is treated as a pause: the job would stay QUEUED or PAUSED instead of COMPLETED with 12 episodes
    @Test
    @DisplayName("I09 budget used up after 12 of 30 episodes: COMPLETED with 12, model appended, no refund, errorCode null")
    void I09_timeLimit() throws Exception {
        Sess session = newSession();
        Player player = join(session, "Ada");
        start(session);
        unlockStage2(session);
        gate.endEarlyAfter(12);

        UUID jobId = startJobId(player, SMALL, EXPLORER);
        awaitStatus(jobId, "COMPLETED");

        Map<String, Object> job = jobRow(jobId);
        assertThat(((Number) job.get("completed_episodes")).intValue()).isEqualTo(12);
        assertThat(((Number) job.get("requested_episodes")).intValue()).isEqualTo(30);
        assertThat(job.get("error_code")).isNull();
        assertThat(job.get("output_model_id")).isNotNull();
        assertThat(episodeRows(jobId)).hasSize(12);
        assertThat(refundRows(jobId)).isZero();
        assertThat(balance(player)).isEqualTo(70);
        assertThat(countModels(player, "TRAINED")).isEqualTo(1L);
        TrainingFinishedData data = (TrainingFinishedData) published(player, "training.finished").get(0).data();
        assertThat(data.refundedAmount()).isZero();
        assertThat(data.job().completedEpisodes()).isEqualTo(12);
    }
}
