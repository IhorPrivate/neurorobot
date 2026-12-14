package ua.nure.neurorobot.training;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Rows I20 and I21: the read side of training (TrainingQuery through the snapshot and the dashboard, and the job route). */
class TrainingQueryIT extends AbstractTrainingIT {

    // red when completedJobs counts every status: the failed job of Bob would count as completed
    @Test
    @DisplayName("I20 snapshot activeTraining while running and lastTraining after; dashboard strategyCounts count every job, trainingJobsCompleted only COMPLETED")
    void I20_queries() throws Exception {
        Sess session = newSession();
        Player ada = join(session, "Ada");
        Player bob = join(session, "Bob");
        start(session);
        TrainingGate.Hold hold = gate.holdAt(3);
        UUID adaJob = startJobId(ada, DEMO, EXPLORER);
        await("the job is held", () -> hold.arrivals() >= 1);

        Json running = snapshot(ada);
        assertThat(running.get("activeTraining").get("id").uuid()).isEqualTo(adaJob);
        assertThat(running.get("activeTraining").get("status").text()).isEqualTo("RUNNING");
        assertThat(running.get("lastTraining").isNull()).isTrue();

        hold.letAll();
        awaitStatus(adaJob, "COMPLETED");
        gate.reset();
        gate.failWith(new ArithmeticException("simulated"));
        UUID bobJob = startJobId(bob, DEMO, EXPLORER);
        awaitStatus(bobJob, "FAILED");

        Json after = snapshot(ada);
        assertThat(after.get("activeTraining").isNull()).isTrue();
        assertThat(after.get("lastTraining").get("id").uuid()).isEqualTo(adaJob);
        assertThat(after.get("lastTraining").get("status").text()).isEqualTo("COMPLETED");
        Json failed = snapshot(bob);
        assertThat(failed.get("lastTraining").get("status").text()).isEqualTo("FAILED");
        assertThat(failed.get("lastTraining").get("errorCode").text()).isEqualTo("NON_FINITE_VALUE");

        HttpResponse<String> response = adminGet(admin, SESSIONS + "/" + session.id() + "/dashboard");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        Json analytics = json(response.body()).get("analytics");
        assertThat(analytics.get("strategyCounts").get("EXPLORER").number()).isEqualTo(2);
        assertThat(analytics.get("strategyCounts").get("CAUTIOUS").number()).isZero();
        assertThat(analytics.get("trainingJobsCompleted").number()).isEqualTo(1);
        Json participants = json(response.body()).get("participants");
        boolean sawStrategy = false;
        for (int i = 0; i < participants.size(); i++) {
            sawStrategy |= "EXPLORER".equals(participants.at(i).get("lastStrategy").text());
        }
        assertThat(sawStrategy).as("lastStrategy on the dashboard").isTrue();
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
