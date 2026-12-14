package ua.nure.neurorobot.attempts;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.simulation.ReferenceModels;

/** Rows T47-T48: a RUNNING attempt that the ticker has never seen continues from its last stored step. */
class AttemptRestartIT extends AttemptItSupport {

    @Test
    @DisplayName("T47 a RUNNING row with 4 steps that the ticker never saw is continued by resumeRunning: steps 1..4 stay, 5..9 are appended, all equal to the plain run")
    void resumeRunning_continuesFromTheLastStoredStep() throws Exception {
        // red when resumeRunning restarts from the initial state (the stored steps 1..4 would collide with new ones)
        Lesson lesson = newLesson();
        Player pupil = join(lesson, "Pupil1", ReferenceModels.ref());
        startSession(lesson);
        UUID attemptId = insertRunningAttempt(pupil, 4);
        assertThat(ticker.liveRuns()).isZero();
        assertThat(stepCount(attemptId)).isEqualTo(4);

        ticker.resumeRunning();

        assertThat(ticker.liveRuns()).isEqualTo(1);
        awaitStatus(attemptId, "SUCCESS");
        assertThat(assertStoredStepsAreThePlainRun(pupil.id(), attemptId)).isEqualTo(9);
        assertThat(attemptRow(attemptId).get("steps")).isEqualTo(9);
        assertThat(attemptRow(attemptId).get("coins_earned")).isEqualTo(60);
        assertThat(activeAttemptId(pupil.id())).isNull();
        assertThat(balance(pupil.id())).isEqualTo(160);
    }

    @Test
    @DisplayName("T48 the same row in a paused session stays parked after resumeRunning (no step in 1.5 s) and completes after the teacher's resume")
    void resumeRunning_inAPausedSession_leavesTheRunParkedUntilTheResume() throws Exception {
        // red when canAdvance is ignored in resumeRunning (a step would be recorded in the paused session)
        Lesson lesson = newLesson();
        Player pupil = join(lesson, "Pupil1", ReferenceModels.ref());
        startSession(lesson);
        pause(lesson);
        UUID attemptId = insertRunningAttempt(pupil, 4);

        ticker.resumeRunning();

        assertThat(ticker.liveRuns()).isZero();
        // a bounded wait on a latch that is never counted down: nothing is expected to happen meanwhile
        assertThat(new CountDownLatch(1).await(1500, TimeUnit.MILLISECONDS)).isFalse();
        assertThat(stepCount(attemptId)).isEqualTo(4);
        assertThat(statusOf(attemptId)).isEqualTo("RUNNING");

        command(lesson, "resume");

        awaitStatus(attemptId, "SUCCESS");
        assertThat(assertStoredStepsAreThePlainRun(pupil.id(), attemptId)).isEqualTo(9);
    }
}
