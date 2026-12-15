package ua.nure.neurorobot.training;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.training.dto.TrainingFinishedData;

/** Rows I14 and I15: a stage that closes and a session that ends. */
class TrainingStageCloseIT extends AbstractTrainingIT {

    // red when UNLOCK does not reach the jobs: C stays QUEUED, or the running jobs are cancelled instead of completed
    @Test
    @DisplayName("I14 UNLOCK: RUNNING jobs complete with the episodes done and a TRAINED model; a QUEUED job without episodes is cancelled STAGE_CLOSED at once")
    void I14_unlock() throws Exception {
        Sess session = newSession();
        Player a = join(session, "Ada");
        Player b = join(session, "Bob");
        Player c = join(session, "Cy");
        start(session);
        TrainingGate.Hold hold = gate.holdEveryRunAt(1);
        UUID jobA = startJobId(a, DEMO, EXPLORER);
        UUID jobB = startJobId(b, DEMO, EXPLORER);
        await("both workers are held", () -> hold.arrivals() >= 2);
        UUID jobC = startJobId(c, DEMO, EXPLORER);
        assertThat(jobStatus(jobC)).isEqualTo("QUEUED");

        unlockStage2(session);

        // the queued job ended inside the unlock transaction, the running ones are only told to stop
        Map<String, Object> queued = jobRow(jobC);
        assertThat(queued.get("status")).isEqualTo("CANCELLED");
        assertThat(queued.get("error_code")).isEqualTo("STAGE_CLOSED");
        assertThat(queued.get("finished_at")).isNotNull();
        assertThat(queued.get("output_model_id")).isNull();
        assertThat(activeJob(c)).isNull();
        assertThat(balance(c)).isEqualTo(100);
        assertThat(countModels(c, "TRAINED")).isZero();
        TrainingFinishedData cancelled = (TrainingFinishedData) published(c, "training.finished").get(0).data();
        assertThat(cancelled.job().status().name()).isEqualTo("CANCELLED");
        assertThat(cancelled.refundedAmount()).isZero();
        assertThat(jobStatus(jobA)).isEqualTo("RUNNING");
        assertThat(jobStatus(jobB)).isEqualTo("RUNNING");

        hold.letAll();
        awaitStatus(jobA, "COMPLETED");
        awaitStatus(jobB, "COMPLETED");
        for (UUID job : new UUID[] {jobA, jobB}) {
            Map<String, Object> row = jobRow(job);
            assertThat(((Number) row.get("completed_episodes")).intValue()).isEqualTo(1);
            UUID output = (UUID) row.get("output_model_id");
            assertThat(output).isNotNull();
            // appendTrained takes no stage: the version is created at the participant's current stage (2 after the unlock)
            assertThat(jdbc.queryForObject("SELECT origin FROM model_versions WHERE id = ?", String.class, output))
                    .isEqualTo("TRAINED");
        }
        assertThat(activeJob(a)).isNull();
        assertThat(activeJob(b)).isNull();
    }

    private void assertEnded(Player player, UUID jobId) {
        Map<String, Object> row = jobRow(jobId);
        assertThat(row.get("status")).isEqualTo("CANCELLED");
        assertThat(row.get("error_code")).isEqualTo("SESSION_FINISHED");
        assertThat(row.get("output_model_id")).isNull();
        assertThat(countModels(player, "TRAINED")).isZero();
        assertThat(refundRows(jobId)).isZero();
        assertThat(balance(player)).isEqualTo(100);
        assertThat(activeJob(player)).isNull();
        TrainingFinishedData data = (TrainingFinishedData) published(player, "training.finished").get(0).data();
        assertThat(data.job().status().name()).isEqualTo("CANCELLED");
        assertThat(data.job().errorCode()).isEqualTo("SESSION_FINISHED");
        assertThat(data.refundedAmount()).isZero();
    }

    // red when a finished or cancelled session refunds the pack or leaves a job unfinished
    @Test
    @DisplayName("I15 FINISH and CANCEL cancel every unfinished job SESSION_FINISHED: no model, no refund, active cleared, training.finished sent")
    void I15_finishAndCancel() throws Exception {
        Sess finishing = newSession();
        Player a = join(finishing, "Ada");
        Player b = join(finishing, "Bob");
        Player c = join(finishing, "Cy");
        start(finishing);
        TrainingGate.Hold hold = gate.holdEveryRunAt(1);
        UUID jobA = startJobId(a, DEMO, EXPLORER);
        UUID jobB = startJobId(b, DEMO, EXPLORER);
        await("both workers are held", () -> hold.arrivals() >= 2);
        UUID jobC = startJobId(c, DEMO, EXPLORER);

        command(finishing, "finish");

        assertEnded(a, jobA);
        assertEnded(b, jobB);
        assertEnded(c, jobC);

        // free the two workers that still sit in the cancelled jobs, then hold one more run
        hold.letAll();
        await("the first two runs have ended", () -> gate.finishedCalls() >= 2);
        gate.reset();
        TrainingGate.Hold second = gate.holdEveryRunAt(1);
        Sess cancelling = newSession(newAdmin());
        Player d = join(cancelling, "Dee");
        start(cancelling);
        UUID jobD = startJobId(d, DEMO, EXPLORER);
        await("the run of D is held", () -> second.arrivals() >= 1);

        command(cancelling, "cancel");

        assertEnded(d, jobD);
        second.letAll();
    }
}
