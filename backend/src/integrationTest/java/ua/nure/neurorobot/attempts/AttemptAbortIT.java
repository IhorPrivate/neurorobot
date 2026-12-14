package ua.nure.neurorobot.attempts;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.simulation.ReferenceModels;

/** Rows T49-T50: the teacher's transitions end running attempts without a score or a coin. */
class AttemptAbortIT extends AttemptItSupport {

    private int runningRows(UUID participantId) {
        Integer rows = jdbc.queryForObject("SELECT count(*) FROM attempts WHERE participant_id = ? AND status = 'RUNNING'",
                Integer.class, participantId);
        return rows;
    }

    private int walletRowsOf(UUID attemptId) {
        Integer rows = jdbc.queryForObject("SELECT count(*) FROM wallet_transactions WHERE source_type = 'ATTEMPT' AND source_id = ?",
                Integer.class, attemptId);
        return rows;
    }

    @Test
    @DisplayName("T49 unlocking stage 2 after step 1 aborts the run with STAGE_CLOSED: no scores, no coins, no wallet row, the attempt stays counted, no step is added later")
    void unlock_abortsTheRunningAttemptOfTheClosedStage() throws Exception {
        // red when the listener is not registered for StageUnlocked (the attempt would go on RUNNING)
        Lesson lesson = newLesson();
        Player pupil = join(lesson, "Pupil1", ReferenceModels.ref());
        startSession(lesson);
        UUID attemptId = startAttempt(pupil);
        awaitSteps(attemptId, 1);

        unlockStageTwo(lesson);

        Map<String, Object> row = attemptRow(attemptId);
        assertThat(row.get("status")).isEqualTo("ABORTED");
        assertThat(row.get("end_reason")).isEqualTo("STAGE_CLOSED");
        assertThat(row.get("finished_at")).isNotNull();
        assertThat(row.get("quality_score")).isNull();
        assertThat(row.get("speed_score")).isNull();
        assertThat(row.get("combined_score")).isNull();
        assertThat(row.get("coins_earned")).isEqualTo(0);
        assertThat(walletRowsOf(attemptId)).isZero();
        assertThat(balance(pupil.id())).isEqualTo(100);
        assertThat(attemptsUsed(pupil.id(), 1)).isEqualTo(1);
        assertThat(activeAttemptId(pupil.id())).isNull();
        assertThat(journalTypes(pupil.id())).contains("attempt_aborted");
        int steps = stepCount(attemptId);
        // a bounded wait on a latch that is never counted down: nothing is expected to happen meanwhile
        assertThat(new CountDownLatch(1).await(1500, TimeUnit.MILLISECONDS)).isFalse();
        assertThat(stepCount(attemptId)).as("no step after the abort").isEqualTo(steps);
        assertThat(statusOf(attemptId)).isEqualTo("ABORTED");
    }

    @Test
    @DisplayName("T50 finish and cancel during a run abort it with SESSION_FINISHED; no RUNNING row is left and the journal has attempt_aborted")
    void finishAndCancel_abortTheRunningAttempt() throws Exception {
        // red when only SessionFinished is handled (the cancelled session would keep a RUNNING attempt)
        for (String action : new String[] {"finish", "cancel"}) {
            Lesson lesson = newLesson();
            Player pupil = join(lesson, "Pupil1", ReferenceModels.ref());
            startSession(lesson);
            UUID attemptId = startAttempt(pupil);
            awaitSteps(attemptId, 1);

            command(lesson, action);

            Map<String, Object> row = attemptRow(attemptId);
            assertThat(row.get("status")).as(action).isEqualTo("ABORTED");
            assertThat(row.get("end_reason")).as(action).isEqualTo("SESSION_FINISHED");
            assertThat(row.get("combined_score")).isNull();
            assertThat(row.get("coins_earned")).isEqualTo(0);
            assertThat(runningRows(pupil.id())).as(action).isZero();
            assertThat(activeAttemptId(pupil.id())).as(action).isNull();
            assertThat(journalTypes(pupil.id())).as(action).contains("attempt_aborted");
            assertThat(walletRowsOf(attemptId)).as(action).isZero();
        }
    }
}
