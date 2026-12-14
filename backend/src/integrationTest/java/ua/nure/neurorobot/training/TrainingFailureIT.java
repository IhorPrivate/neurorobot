package ua.nure.neurorobot.training;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.training.dto.TrainingFinishedData;
import ua.nure.neurorobot.training.service.StopReason;
import ua.nure.neurorobot.training.service.TrainError;

/** Rows I06 and I10: a failed job is refunded once. */
class TrainingFailureIT extends AbstractTrainingIT {

    private UUID failedJob(Sess session, Player player) throws Exception {
        start(session);
        unlockStage2(session);
        gate.failWith(new ArithmeticException("simulated overflow"));
        UUID jobId = startJobId(player, SMALL, EXPLORER);
        awaitStatus(jobId, "FAILED");
        return jobId;
    }

    // red when the refund is skipped: the balance stays 70 and no REFUND row exists
    @Test
    @DisplayName("I06 a NON_FINITE failure at stage 2: FAILED NON_FINITE_VALUE, refund 30 (refund:<jobId>), balance 100, active cleared, refundedAmount 30")
    void I06_nonFiniteFailure_refunds() throws Exception {
        Sess session = newSession();
        Player player = join(session, "Ada");
        UUID jobId = failedJob(session, player);

        Map<String, Object> row = jobRow(jobId);
        assertThat(row.get("error_code")).isEqualTo("NON_FINITE_VALUE");
        assertThat(row.get("output_model_id")).isNull();
        assertThat(row.get("finished_at")).isNotNull();
        assertThat(completedEpisodes(jobId)).isZero();
        Map<String, Object> refund = jdbc.queryForMap(
                "SELECT amount, balance_after, idempotency_key FROM wallet_transactions WHERE reason = 'REFUND' AND source_id = ?", jobId);
        assertThat(((Number) refund.get("amount")).intValue()).isEqualTo(30);
        assertThat(((Number) refund.get("balance_after")).intValue()).isEqualTo(100);
        assertThat(refund.get("idempotency_key")).isEqualTo("refund:" + jobId);
        assertThat(balance(player)).isEqualTo(100);
        assertThat(activeJob(player)).isNull();
        assertThat(countModels(player, "TRAINED")).isZero();

        RealtimeMessage finished = published(player, "training.finished").get(0);
        TrainingFinishedData data = (TrainingFinishedData) finished.data();
        assertThat(data.refundedAmount()).isEqualTo(30);
        assertThat(data.walletBalance()).isEqualTo(100);
        assertThat(data.job().status().name()).isEqualTo("FAILED");
        assertThat(data.job().errorCode()).isEqualTo("NON_FINITE_VALUE");
    }

    // red when the refund is booked before the status check: a second finalise adds a REFUND row or a message
    @Test
    @DisplayName("I10 a FAILED job has one REFUND row; finalising again adds none and publishes nothing")
    void I10_refundOnce() throws Exception {
        Sess session = newSession();
        Player player = join(session, "Ada");
        UUID jobId = failedJob(session, player);
        assertThat(refundRows(jobId)).isEqualTo(1L);
        int messages = published(player, "training.finished").size();
        long version = stateVersionInDb(player);

        finaliser.finalise(player.id(), jobId, StopReason.NONE, TrainError.NON_FINITE);
        finaliser.finalise(player.id(), jobId, StopReason.NONE, TrainError.NONE);

        assertThat(refundRows(jobId)).isEqualTo(1L);
        assertThat(published(player, "training.finished")).hasSize(messages);
        assertThat(balance(player)).isEqualTo(100);
        assertThat(jobStatus(jobId)).isEqualTo("FAILED");
        assertThat(stateVersionInDb(player)).isGreaterThanOrEqualTo(version);
    }
}
