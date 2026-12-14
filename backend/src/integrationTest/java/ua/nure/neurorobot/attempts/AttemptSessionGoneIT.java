package ua.nure.neurorobot.attempts;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import ua.nure.neurorobot.simulation.ReferenceModels;

/** Row T69: a run whose session row disappears stops quietly, with the real session query and transactions. */
@ExtendWith(OutputCaptureExtension.class)
class AttemptSessionGoneIT extends AttemptItSupport {

    @Test
    @DisplayName("T69 the session row is deleted while the attempt runs: the run leaves the ticker within the wait, with no rollback exception and no failure-streak ERROR in the log")
    void sessionDeleted_whileRunning_stopsTheRunQuietly(CapturedOutput output) throws Exception {
        // red when the lock failure is caught inside the tick transaction (UnexpectedRollbackException, three failed ticks)
        Lesson lesson = newLesson();
        Player pupil = join(lesson, "Pupil1", ReferenceModels.ref());
        startSession(lesson);
        UUID attemptId = startAttempt(pupil);
        awaitSteps(attemptId, 1);
        assertThat(ticker.liveRuns()).isEqualTo(1);

        jdbc.update("DELETE FROM game_sessions WHERE id = ?", lesson.id());

        await("the run leaves the ticker", () -> ticker.liveRuns() == 0);
        assertThat(statusOf(attemptId)).as("the attempt row went with the session").isNull();
        assertThat(output.getAll()).doesNotContain("UnexpectedRollbackException").doesNotContain("ticks in a row");
    }
}
