package ua.nure.neurorobot.training.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.training.dto.TrainingJobStatus;

/** Rows U07 to U11: the decision table of a stopped job (plan 5.5). */
class JobSettlementTest {

    private static SettlementFacts facts(SessionStatus status, int sessionStage, boolean canAdvance, int jobStage, int requested,
            int completed, StopReason stop, TrainError error) {
        return new SettlementFacts(status, sessionStage, canAdvance, jobStage, requested, completed, stop, error);
    }

    private static SettlementFacts active(int requested, int completed, StopReason stop, TrainError error) {
        return facts(SessionStatus.ACTIVE, 1, true, 1, requested, completed, stop, error);
    }

    private static void assertOutcome(JobOutcome outcome, TrainingJobStatus status, String code, boolean refund, boolean append) {
        assertThat(outcome.status()).isEqualTo(status);
        assertThat(outcome.errorCode()).isEqualTo(code);
        assertThat(outcome.refund()).isEqualTo(refund);
        assertThat(outcome.appendModel()).isEqualTo(append);
    }

    @Test
    @DisplayName("U07 a finished or cancelled session cancels the job without refund, even with an error")
    void U07_sessionOver_cancelsWithoutRefund() {
        // red when rows 1 and 2 are swapped: the error row would refund
        for (SessionStatus over : new SessionStatus[] {SessionStatus.FINISHED, SessionStatus.CANCELLED}) {
            for (TrainError error : TrainError.values()) {
                JobOutcome outcome = JobSettlement.decide(facts(over, 1, false, 1, 30, 10, StopReason.NONE, error));
                assertOutcome(outcome, TrainingJobStatus.CANCELLED, "SESSION_FINISHED", false, false);
                assertThat(outcome.isFinal()).isTrue();
            }
        }
    }

    @Test
    @DisplayName("U08 NON_FINITE and INTERNAL fail the job with their codes and refund")
    void U08_errors_failWithRefund() {
        // red when both errors map to INTERNAL
        assertOutcome(JobSettlement.decide(active(30, 10, StopReason.NONE, TrainError.NON_FINITE)),
                TrainingJobStatus.FAILED, "NON_FINITE_VALUE", true, false);
        assertOutcome(JobSettlement.decide(active(30, 10, StopReason.NONE, TrainError.INTERNAL)),
                TrainingJobStatus.FAILED, "INTERNAL", true, false);
    }

    @Test
    @DisplayName("U09 a changed stage completes a job with episodes and cancels one without, with refund")
    void U09_stageChanged() {
        // red when row 4 does not refund the job without episodes
        SettlementFacts withEpisodes = facts(SessionStatus.ACTIVE, 2, true, 1, 30, 4, StopReason.NONE, TrainError.NONE);
        SettlementFacts without = facts(SessionStatus.ACTIVE, 2, false, 1, 30, 0, StopReason.NONE, TrainError.NONE);
        assertOutcome(JobSettlement.decide(withEpisodes), TrainingJobStatus.COMPLETED, null, false, true);
        assertOutcome(JobSettlement.decide(without), TrainingJobStatus.CANCELLED, "STAGE_CLOSED", true, false);
    }

    @Test
    @DisplayName("U10 all episodes done completes; a used-up budget completes with episodes and fails TIME_LIMIT with refund at 0")
    void U10_doneAndTimeLimit() {
        // red when 0 episodes are treated as COMPLETED in row 8
        assertOutcome(JobSettlement.decide(active(30, 30, StopReason.NONE, TrainError.NONE)),
                TrainingJobStatus.COMPLETED, null, false, true);
        assertOutcome(JobSettlement.decide(active(30, 12, StopReason.NONE, TrainError.NONE)),
                TrainingJobStatus.COMPLETED, null, false, true);
        assertOutcome(JobSettlement.decide(active(30, 0, StopReason.NONE, TrainError.NONE)),
                TrainingJobStatus.FAILED, "TIME_LIMIT", true, false);
    }

    @Test
    @DisplayName("U11 SHUTDOWN queues, PAUSE pauses or queues by canAdvance, and finals never revert")
    void U11_nonFinalOutcomes() {
        // red when row 7 returns PAUSED always
        JobOutcome shutdown = JobSettlement.decide(active(30, 10, StopReason.SHUTDOWN, TrainError.NONE));
        assertOutcome(shutdown, TrainingJobStatus.QUEUED, null, false, false);
        assertThat(shutdown.isFinal()).isFalse();
        JobOutcome paused = JobSettlement.decide(facts(SessionStatus.ACTIVE, 1, false, 1, 30, 10, StopReason.PAUSE, TrainError.NONE));
        assertOutcome(paused, TrainingJobStatus.PAUSED, null, false, false);
        assertThat(paused.isFinal()).isFalse();
        assertOutcome(JobSettlement.decide(active(30, 10, StopReason.PAUSE, TrainError.NONE)),
                TrainingJobStatus.QUEUED, null, false, false);
        // a pause request never reverts a job whose episodes are all done
        assertOutcome(JobSettlement.decide(active(30, 30, StopReason.PAUSE, TrainError.NONE)),
                TrainingJobStatus.COMPLETED, null, false, true);
        assertOutcome(JobSettlement.decide(active(30, 30, StopReason.SHUTDOWN, TrainError.NONE)),
                TrainingJobStatus.COMPLETED, null, false, true);
    }
}
