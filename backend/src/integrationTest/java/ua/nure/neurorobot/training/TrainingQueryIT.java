package ua.nure.neurorobot.training;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Rows I20 and I21: the read side of training (TrainingQuery and the job route). */
class TrainingQueryIT extends AbstractTrainingIT {

    // red when completedJobs counts every status: the failed job of Bob would count as completed
    @Test
    @DisplayName("I20 TrainingQuery: active while running, lastFinished and lastStrategy after; strategyCounts count every job, completedJobs only COMPLETED")
    void I20_queries() throws Exception {
        Sess session = newSession();
        Player ada = join(session, "Ada");
        Player bob = join(session, "Bob");
        start(session);
        TrainingGate.Hold hold = gate.holdAt(3);
        UUID adaJob = startJobId(ada, DEMO, EXPLORER);
        await("the job is held", () -> hold.arrivals() >= 1);

        var running = query.active(ada.id()).orElseThrow();
        assertThat(running.id()).isEqualTo(adaJob);
        assertThat(running.status().name()).isEqualTo("RUNNING");
        assertThat(query.lastFinished(ada.id())).isEmpty();
        assertThat(query.lastStrategy(ada.id()).orElseThrow().name()).isEqualTo("EXPLORER");
        Json runningSnap = snapshot(ada);
        assertThat(runningSnap.get("activeTraining").get("id").uuid()).as(runningSnap.toString()).isEqualTo(adaJob);
        assertThat(runningSnap.get("activeTraining").get("status").text()).isEqualTo("RUNNING");
        assertThat(runningSnap.get("lastTraining").isNull()).isTrue();

        hold.letAll();
        awaitStatus(adaJob, "COMPLETED");
        gate.reset();
        gate.failWith(new ArithmeticException("simulated"));
        UUID bobJob = startJobId(bob, DEMO, EXPLORER);
        awaitStatus(bobJob, "FAILED");

        assertThat(query.active(ada.id())).isEmpty();
        var last = query.lastFinished(ada.id()).orElseThrow();
        assertThat(last.id()).isEqualTo(adaJob);
        assertThat(last.status().name()).isEqualTo("COMPLETED");
        var failed = query.lastFinished(bob.id()).orElseThrow();
        assertThat(failed.status().name()).isEqualTo("FAILED");
        assertThat(failed.errorCode()).isEqualTo("NON_FINITE_VALUE");

        var counts = query.strategyCounts(session.id());
        assertThat(counts.get(ua.nure.neurorobot.worlds.sdk.TrainingStrategy.EXPLORER)).isEqualTo(2);
        assertThat(counts.getOrDefault(ua.nure.neurorobot.worlds.sdk.TrainingStrategy.CAUTIOUS, 0)).isZero();
        assertThat(query.completedJobs(session.id())).isEqualTo(1);

        // the same facts through the routes of feature 12
        Json adaSnap = snapshot(ada);
        assertThat(adaSnap.get("activeTraining").isNull()).as(adaSnap.toString()).isTrue();
        assertThat(adaSnap.get("lastTraining").get("id").uuid()).isEqualTo(adaJob);
        assertThat(adaSnap.get("lastTraining").get("status").text()).isEqualTo("COMPLETED");
        Json bobSnap = snapshot(bob);
        assertThat(bobSnap.get("lastTraining").get("id").uuid()).isEqualTo(bobJob);
        assertThat(bobSnap.get("lastTraining").get("status").text()).isEqualTo("FAILED");
        HttpResponse<String> dash = adminGet(admin, SESSIONS + "/" + session.id() + "/dashboard");
        assertThat(dash.statusCode()).as(dash.body()).isEqualTo(200);
        Json analytics = json(dash.body()).get("analytics");
        assertThat(analytics.get("trainingJobsCompleted").number()).as(analytics.toString()).isEqualTo(1);
        assertThat(analytics.get("strategyCounts").get("EXPLORER").number()).isEqualTo(2);
        assertThat(analytics.get("strategyCounts").get("CAUTIOUS").number()).isZero();
        Json participants = json(dash.body()).get("participants");
        int seen = 0;
        for (int i = 0; i < participants.size(); i++) {
            Json p = participants.at(i);
            if (p.get("participant").get("participantId").uuid().equals(ada.id())
                    || p.get("participant").get("participantId").uuid().equals(bob.id())) {
                assertThat(p.get("activeTrainingJobId").isNull()).as(p.toString()).isTrue();
                assertThat(p.get("lastStrategy").text()).isEqualTo("EXPLORER");
                seen++;
            }
        }
        assertThat(seen).isEqualTo(2);
    }

    private Json snapshot(Player player) throws Exception {
        HttpResponse<String> response = playerGet(player, "/api/v1/player/me/snapshot");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return json(response.body());
    }

    // red when the participant filter is dropped from the lookup: Bob reads Ada's job
    @Test
    @DisplayName("I21 GET /player/train/{id}: an own job with its episodes in order; another participant's job is 404 TRAINING_JOB_NOT_FOUND")
    void I21_getJob() throws Exception {
        Sess session = newSession();
        Player ada = join(session, "Ada");
        Player bob = join(session, "Bob");
        start(session);
        UUID jobId = startJobId(ada, DEMO, EXPLORER);
        awaitStatus(jobId, "COMPLETED");

        HttpResponse<String> own = playerGet(ada, "/api/v1/player/train/" + jobId);
        assertThat(own.statusCode()).as(own.body()).isEqualTo(200);
        Json job = json(own.body());
        assertThat(job.get("id").uuid()).isEqualTo(jobId);
        assertThat(job.get("status").text()).isEqualTo("COMPLETED");
        Json episodes = job.get("episodes");
        assertThat(episodes.size()).isEqualTo(30);
        for (int i = 0; i < 30; i++) {
            assertThat(episodes.at(i).get("episodeNo").number()).isEqualTo(i + 1);
        }
        assertThat(job.get("summary").get("meanReward").isNull()).isFalse();

        problem(playerGet(bob, "/api/v1/player/train/" + jobId), 404, "TRAINING_JOB_NOT_FOUND");
        problem(playerGet(ada, "/api/v1/player/train/" + UUID.randomUUID()), 404, "TRAINING_JOB_NOT_FOUND");
    }
}
