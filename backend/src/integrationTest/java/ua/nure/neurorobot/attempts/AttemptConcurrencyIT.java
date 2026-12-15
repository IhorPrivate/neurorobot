package ua.nure.neurorobot.attempts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataAccessException;
import ua.nure.neurorobot.simulation.ReferenceModels;

/** Rows T40-T43: the two database invariants under concurrency and with the service check bypassed. */
@ExtendWith(OutputCaptureExtension.class)
class AttemptConcurrencyIT extends AttemptItSupport {

    /** Runs both calls behind one latch; every wait is bounded. */
    private List<HttpResponse<String>> together(Callable<HttpResponse<String>> first, Callable<HttpResponse<String>> second)
            throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch go = new CountDownLatch(1);
            List<Future<HttpResponse<String>>> futures = new ArrayList<>();
            for (Callable<HttpResponse<String>> call : List.of(first, second)) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    if (!go.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("start gate never opened");
                    }
                    return call.call();
                }));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).as("both threads ready").isTrue();
            go.countDown();
            List<HttpResponse<String>> answers = new ArrayList<>();
            for (Future<HttpResponse<String>> future : futures) {
                answers.add(future.get(WAIT, TimeUnit.SECONDS));
            }
            return answers;
        } finally {
            pool.shutdownNow();
        }
    }

    private int runningRows(UUID participantId) {
        Integer rows = jdbc.queryForObject("SELECT count(*) FROM attempts WHERE participant_id = ? AND status = 'RUNNING'",
                Integer.class, participantId);
        return rows;
    }

    @Test
    @DisplayName("T40 two concurrent starts with different command ids and one expected version: one 201, one 409 STATE_VERSION_CONFLICT, one RUNNING row, one attempt used")
    void start_twoConcurrentCommands_oneWinsTheVersionRace() throws Exception {
        // red when the attempt insert and the counter run in a REQUIRES_NEW transaction (both starts would get 201)
        Lesson lesson = newLesson();
        Player pupil = join(lesson, "Pupil1", ReferenceModels.ref());
        startSession(lesson);
        long version = participantVersion(pupil.id());

        List<HttpResponse<String>> answers = together(() -> startRaw(pupil, UUID.randomUUID(), version),
                () -> startRaw(pupil, UUID.randomUUID(), version));

        List<Integer> statuses = answers.stream().map(HttpResponse::statusCode).sorted().toList();
        assertThat(statuses).as(answers.toString()).containsExactly(201, 409);
        HttpResponse<String> loser = answers.get(0).statusCode() == 409 ? answers.get(0) : answers.get(1);
        assertProblem(loser, 409, "STATE_VERSION_CONFLICT");
        assertThat(runningRows(pupil.id())).isEqualTo(1);
        assertThat(attemptRows(pupil.id())).isEqualTo(1);
        assertThat(attemptsUsed(pupil.id(), 1)).isEqualTo(1);
    }

    @Test
    @DisplayName("T41 two concurrent starts with the same command id: both 201, one marked Idempotent-Replay, one attempt, one attempt used")
    void start_twoConcurrentIdenticalCommands_runOnce() throws Exception {
        // red when the replay is not recognised (the second start would conflict or start a second attempt)
        Lesson lesson = newLesson();
        Player pupil = join(lesson, "Pupil1", ReferenceModels.ref());
        startSession(lesson);
        long version = participantVersion(pupil.id());
        UUID commandId = UUID.randomUUID();

        List<HttpResponse<String>> answers = together(() -> startRaw(pupil, commandId, version),
                () -> startRaw(pupil, commandId, version));

        assertThat(answers).extracting(HttpResponse::statusCode).as(answers.toString()).containsExactly(201, 201);
        long replays = answers.stream().filter(a -> a.headers().firstValue("Idempotent-Replay").map("true"::equals).orElse(false))
                .count();
        assertThat(replays).isEqualTo(1L);
        assertThat(tree(answers.get(0)).path("attempt").path("id").asString())
                .isEqualTo(tree(answers.get(1)).path("attempt").path("id").asString());
        assertThat(attemptRows(pupil.id())).isEqualTo(1);
        assertThat(attemptsUsed(pupil.id(), 1)).isEqualTo(1);
    }

    @Test
    @DisplayName("T42 the database refuses a second RUNNING row; with the service check bypassed the API answers 409 ATTEMPT_RUNNING, not 500")
    void start_whenARunningRowExistsBehindTheServicesBack_answers409() throws Exception {
        // red when the uq_one_active_attempt_per_player branch of the translation is removed (500 instead of 409)
        Lesson lesson = newLesson();
        Player pupil = join(lesson, "Pupil1", ReferenceModels.ref());
        startSession(lesson);
        insertBareAttempt(pupil, 3, "RUNNING");

        assertThatThrownBy(() -> insertBareAttempt(pupil, 2, "RUNNING")).isInstanceOf(DataAccessException.class)
                .hasMessageContaining("uq_one_active_attempt_per_player");
        assertThat(activeAttemptId(pupil.id())).as("the pointer of the participant was not set").isNull();

        HttpResponse<String> response = startRaw(pupil, UUID.randomUUID(), participantVersion(pupil.id()));

        assertProblem(response, 409, "ATTEMPT_RUNNING");
        assertThat(attemptRows(pupil.id())).isEqualTo(1);
        assertThat(attemptsUsed(pupil.id(), 1)).as("the counter rolled back with the failed start").isZero();
    }

    @Test
    @DisplayName("T71 with a RUNNING attempt of the pupil (active pointer set) a start with the current version answers 409 ATTEMPT_RUNNING from the guard: no insert is tried, so the database logs no unique violation")
    void start_whenAnAttemptIsRunning_isRefusedByTheGuardNotByTheDatabase(CapturedOutput output) throws Exception {
        // red when the guard does not see the running attempt (the start would reach the insert and the unique index)
        Lesson lesson = newLesson();
        Player pupil = join(lesson, "Pupil1", ReferenceModels.ref());
        startSession(lesson);
        UUID running = insertRunningAttempt(pupil, 2);
        assertThat(activeAttemptId(pupil.id())).isEqualTo(running);

        HttpResponse<String> response = startRaw(pupil, UUID.randomUUID(), participantVersion(pupil.id()));

        assertProblem(response, 409, "ATTEMPT_RUNNING");
        assertThat(attemptRows(pupil.id())).isEqualTo(1);
        assertThat(attemptsUsed(pupil.id(), 1)).isEqualTo(1);
        assertThat(output.getAll()).doesNotContain("uq_one_active_attempt_per_player");
    }

    @Test
    @DisplayName("T43 the database refuses attempt number 4 and a duplicate number; with attempt 1 present and attempts_used 0 the API answers 422 ATTEMPT_LIMIT_REACHED")
    void start_whenTheNumberIsTakenBehindTheServicesBack_answers422() throws Exception {
        // red when the constraint name is not mapped (a 500 instead of the 422 problem)
        Lesson lesson = newLesson();
        Player pupil = join(lesson, "Pupil1", ReferenceModels.ref());
        startSession(lesson);

        assertThatThrownBy(() -> insertBareAttempt(pupil, 4, "FAILURE")).isInstanceOf(DataAccessException.class)
                .hasMessageContaining("attempts_attempt_no_check");
        insertBareAttempt(pupil, 1, "FAILURE");
        assertThatThrownBy(() -> insertBareAttempt(pupil, 1, "FAILURE")).isInstanceOf(DataAccessException.class)
                .hasMessageContaining("attempts_participant_id_stage_no_attempt_no_key");
        assertThat(attemptsUsed(pupil.id(), 1)).isZero();

        HttpResponse<String> response = startRaw(pupil, UUID.randomUUID(), participantVersion(pupil.id()));

        assertProblem(response, 422, "ATTEMPT_LIMIT_REACHED");
        assertThat(attemptRows(pupil.id())).isEqualTo(1);
        assertThat(runningRows(pupil.id())).isZero();
    }
}
