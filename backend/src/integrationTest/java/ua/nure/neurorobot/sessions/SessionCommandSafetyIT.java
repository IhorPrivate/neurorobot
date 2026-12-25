package ua.nure.neurorobot.sessions;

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
import org.junit.jupiter.api.Test;

/** Rows I03 to I06: idempotency, stale versions, the row lock, permissions and validation of the admin commands. */
class SessionCommandSafetyIT extends SessionItSupport {

    private Created startedSession() throws Exception {
        Created created = newSession();
        run(created.id(), "start", 0);
        return created;
    }

    // red when: a replay writes a second row or increments the version again, the replay carries no
    // Idempotent-Replay header or another body, or the same command id with another body is not COMMAND_ID_REUSED
    @Test
    void I03_pause_sameCommandTwice_replaysTheFirstAnswer_otherBodyIsCommandIdReused() throws Exception {
        Created session = startedSession();
        UUID commandId = UUID.randomUUID();
        String path = SESSIONS + "/" + session.id() + "/pause";
        String body = pauseBody(commandId, 1, "first message");

        HttpResponse<String> first = adminPost(path, body);
        HttpResponse<String> second = adminPost(path, body);

        assertThat(first.statusCode()).as(first.body()).isEqualTo(200);
        assertThat(second.statusCode()).as(second.body()).isEqualTo(200);
        assertThat(first.headers().firstValue("Idempotent-Replay")).isEmpty();
        assertThat(second.headers().firstValue("Idempotent-Replay")).contains("true");
        assertThat(json(second.body()).raw()).isEqualTo(json(first.body()).raw());
        assertThat(json(first.body()).get("version").number()).isEqualTo(2);
        assertThat(countControlRows(session.id(), commandId)).isEqualTo(1);
        assertThat(versionInDb(session.id())).isEqualTo(2L);

        HttpResponse<String> reused = adminPost(path, pauseBody(commandId, 1, "another message"));

        problem(reused, 409, "COMMAND_ID_REUSED");
        assertThat(versionInDb(session.id())).isEqualTo(2L);
        assertThat(countControlRows(session.id(), commandId)).isEqualTo(1);
    }

    // red when: the version check is dropped (the stale start is applied), the conflict carries no currentStateVersion,
    // an illegal transition answers anything but 409 ILLEGAL_TRANSITION (a 500), or a refused command leaves a control row
    @Test
    void I04_staleVersionAndIllegalTransition_areConflicts_andLeaveNoRow() throws Exception {
        Created session = newSession();

        Json stale = problem(command(admin, session.id(), "start", 5), 409, "STATE_VERSION_CONFLICT");

        assertThat(stale.get("currentStateVersion").number()).isZero();
        assertThat(statusInDb(session.id())).isEqualTo("LOBBY");

        run(session.id(), "start", 0);
        problem(command(admin, session.id(), "resume", 1), 409, "ILLEGAL_TRANSITION");

        assertThat(controlTypes(session.id())).containsExactly("CREATE", "START");
        assertThat(versionInDb(session.id())).isEqualTo(1L);
    }

    // red when: the session row is loaded without FOR UPDATE (both pauses with the same expected version succeed)
    @Test
    void I05_pause_twoThreadsWithTheSameExpectedVersion_oneWinsTheOtherConflicts() throws Exception {
        Created session = startedSession();
        String path = SESSIONS + "/" + session.id() + "/pause";
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch gate = new CountDownLatch(1);
            List<Future<HttpResponse<String>>> answers = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                String body = pauseBody(UUID.randomUUID(), 1, "thread " + i);
                answers.add(pool.submit(() -> {
                    assertThat(gate.await(WAIT, TimeUnit.SECONDS)).isTrue();
                    return adminPost(path, body);
                }));
            }
            gate.countDown();
            HttpResponse<String> one = answers.get(0).get(WAIT, TimeUnit.SECONDS);
            HttpResponse<String> two = answers.get(1).get(WAIT, TimeUnit.SECONDS);

            List<Integer> statuses = new ArrayList<>(List.of(one.statusCode(), two.statusCode()));
            statuses.sort(Integer::compare);
            assertThat(statuses).as(one.body() + " / " + two.body()).containsExactly(200, 409);
            HttpResponse<String> loser = one.statusCode() == 409 ? one : two;
            Json conflict = problem(loser, 409, "STATE_VERSION_CONFLICT");
            assertThat(conflict.get("currentStateVersion").number()).isEqualTo(2);
            assertThat(versionInDb(session.id())).isEqualTo(2L);
            assertThat(controlTypes(session.id()).stream().filter("PAUSE"::equals).count()).isEqualTo(1);
        } finally {
            pool.shutdownNow();
            assertThat(pool.awaitTermination(WAIT, TimeUnit.SECONDS)).isTrue();
        }
    }

    // red when: the ownership check is skipped (another admin may start, read the dashboard or rotate the screen token),
    // an unknown id is not 404, a missing cookie is not 401, a missing CSRF token is not CSRF_INVALID, or a constraint of
    // the request records is not enforced
    @Test
    void I06_permissionsAndValidation_ofTheAdminRoutes() throws Exception {
        Created session = newSession();
        String start = SESSIONS + "/" + session.id() + "/start";
        String body = commandBody(UUID.randomUUID(), 0);

        problem(postJson(start, body, csrf), 401, "UNAUTHENTICATED");

        Admin other = newAdmin();
        problem(adminPost(other, start, body), 403, "FORBIDDEN");
        problem(adminGet(other, SESSIONS + "/" + session.id() + "/dashboard"), 403, "FORBIDDEN");
        problem(adminPost(other, SESSIONS + "/" + session.id() + "/screen-token", ""), 403, "FORBIDDEN");
        assertThat(statusInDb(session.id())).as("the foreign start changed nothing").isEqualTo("LOBBY");

        problem(adminPost(SESSIONS + "/" + UUID.randomUUID() + "/start", body), 404, "SESSION_NOT_FOUND");
        problem(adminPostWithoutCsrf(start, body), 403, "CSRF_INVALID");
        assertThat(statusInDb(session.id())).isEqualTo("LOBBY");

        Json empty = problem(adminPost(start, "{}"), 400, "VALIDATION_FAILED");
        assertThat(empty.get("errors").items()).extracting(error -> error.get("field").text()).contains("commandId", "expectedStateVersion");
        Json badStage = problem(adminPost(SESSIONS + "/" + session.id() + "/unlock", unlockBody(UUID.randomUUID(), 0, 6)), 400,
                "VALIDATION_FAILED");
        assertThat(badStage.get("errors").items()).extracting(error -> error.get("field").text()).contains("stage");
        Json longMessage = problem(adminPost(SESSIONS + "/" + session.id() + "/pause",
                pauseBody(UUID.randomUUID(), 0, "x".repeat(201))), 400, "VALIDATION_FAILED");
        assertThat(longMessage.get("errors").items()).extracting(error -> error.get("field").text()).contains("message");
        problem(adminPost(start, "{\"commandId\":"), 400, "MALFORMED_REQUEST");
        Json badWorld = problem(adminPost(SESSIONS, createBody(UUID.randomUUID(), "robotics", "one")), 400, "VALIDATION_FAILED");
        assertThat(badWorld.get("errors").items()).extracting(error -> error.get("field").text()).contains("worldVersion");
    }

    // red when: UnlockStageRequest.stage is bounded wrongly (6 or 1 reaches the service, or 3 is refused by validation)
    @Test
    void I08_unlock_stageBounds_andAStageTheServiceRefuses() throws Exception {
        Created session = newSession();
        String unlock = SESSIONS + "/" + session.id() + "/unlock";

        for (int stage : new int[] {6, 1}) {
            Json refused = problem(adminPost(unlock, unlockBody(UUID.randomUUID(), 0, stage)), 400, "VALIDATION_FAILED");
            assertThat(refused.get("errors").items()).as("stage " + stage)
                    .extracting(error -> error.get("field").text()).contains("stage");
        }
        problem(adminPost(unlock, unlockBody(UUID.randomUUID(), 0, 3)), 409, "ILLEGAL_TRANSITION");

        assertThat(statusInDb(session.id())).isEqualTo("LOBBY");
        assertThat(versionInDb(session.id())).isZero();
        assertThat(controlTypes(session.id())).containsExactly("CREATE");
    }
}
