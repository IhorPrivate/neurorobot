package ua.nure.neurorobot.attempts;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.simulation.ReferenceModels;

/** Row T46: the teacher's pause freezes a run and the resume continues it from the stored state. */
class AttemptPauseResumeIT extends AttemptItSupport {

    @Test
    @DisplayName("T46 a pause after step 2 stops the run for 1.5 s and leaves the ticker; the resume ends in SUCCESS with 9 steps equal to the plain run")
    void pauseAndResume_freezeTheRunAndContinueItBitForBit() throws Exception {
        // red when the canAdvance check is dropped (steps keep arriving while the session is paused)
        Lesson lesson = newLesson();
        Player pupil = join(lesson, "Pupil1", ReferenceModels.ref());
        startSession(lesson);
        UUID attemptId = startAttempt(pupil);
        awaitSteps(attemptId, 2);

        pause(lesson);
        int atPause = stepCount(attemptId);
        assertThat(atPause).isBetween(2, 4);

        // a bounded wait on a latch that is never counted down: nothing is expected to happen meanwhile
        assertThat(new CountDownLatch(1).await(1500, TimeUnit.MILLISECONDS)).isFalse();
        assertThat(stepCount(attemptId)).as("no step while paused").isEqualTo(atPause);
        assertThat(statusOf(attemptId)).isEqualTo("RUNNING");
        assertThat(ticker.liveRuns()).as("the paused run left the ticker").isZero();

        command(lesson, "resume");

        awaitStatus(attemptId, "SUCCESS");
        assertThat(assertStoredStepsAreThePlainRun(pupil.id(), attemptId)).isEqualTo(9);
        assertThat(attemptRow(attemptId).get("steps")).isEqualTo(9);
    }
}
