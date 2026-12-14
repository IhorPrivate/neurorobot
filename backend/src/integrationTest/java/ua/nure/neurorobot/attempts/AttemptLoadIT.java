package ua.nure.neurorobot.attempts;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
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
import ua.nure.neurorobot.simulation.ReferenceModels;

/** Row T56: a class of pupils starts together; every run ends on its own and no tick fails. */
@ExtendWith(OutputCaptureExtension.class)
class AttemptLoadIT extends AttemptItSupport {

    private static final int PUPILS = 24;

    @Test
    @DisplayName("T56 24 pupils start at once: every attempt is final within the wait, its steps are contiguous from 1, no tick failure is logged")
    void load_twentyFourPupilsStartTogether_allRunsEnd(CapturedOutput output) throws Exception {
        // red when ticks block each other or one failure parks a run (a row would stay RUNNING or a failure line would appear)
        Lesson lesson = newLesson();
        List<Player> pupils = new ArrayList<>();
        for (int i = 0; i < PUPILS; i++) {
            pupils.add(switch (i % 3) {
                case 0 -> join(lesson, "Pupil" + i, ReferenceModels.ref());
                case 1 -> join(lesson, "Pupil" + i, ReferenceModels.fwd());
                default -> join(lesson, "Pupil" + i);
            });
        }
        startSession(lesson);
        ExecutorService pool = Executors.newFixedThreadPool(PUPILS);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<HttpResponse<String>>> answers = new ArrayList<>();
        try {
            for (Player pupil : pupils) {
                long version = participantVersion(pupil.id());
                answers.add(pool.submit(() -> {
                    go.await(10, TimeUnit.SECONDS);
                    return startRaw(pupil, UUID.randomUUID(), version);
                }));
            }
            go.countDown();
            List<UUID> ids = new ArrayList<>();
            for (Future<HttpResponse<String>> answer : answers) {
                HttpResponse<String> response = answer.get(WAIT, TimeUnit.SECONDS);
                assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
                ids.add(UUID.fromString(tree(response).path("attempt").path("id").asString()));
            }
            await("all attempts final", () -> {
                Integer open = jdbc.queryForObject("SELECT count(*) FROM attempts WHERE participant_id IN "
                        + "(SELECT id FROM participants WHERE session_id = ?) AND status = 'RUNNING'", Integer.class, lesson.id());
                return open == 0;
            });
            for (int i = 0; i < ids.size(); i++) {
                UUID id = ids.get(i);
                assertThat(statusOf(id)).as("attempt of pupil " + i).isIn("SUCCESS", "FAILURE");
                Integer steps = jdbc.queryForObject("SELECT count(*) FROM attempt_steps WHERE attempt_id = ?", Integer.class, id);
                Integer max = jdbc.queryForObject("SELECT max(step_no) FROM attempt_steps WHERE attempt_id = ?", Integer.class, id);
                assertThat(steps).as("steps of pupil " + i).isPositive().isEqualTo(max);
                assertThat(activeAttemptId(pupils.get(i).id())).isNull();
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(output.getAll()).doesNotContain("Tick of attempt").doesNotContain("ticks in a row");
    }
}
