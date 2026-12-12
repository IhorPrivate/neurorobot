package ua.nure.neurorobot.sessions;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.sessions.service.SessionCodeGenerator;

/** Rows I07 to I10: the one-live-session rule, concurrent creates, create errors and the list of sessions. */
class SessionCreateIT extends SessionItSupport {

    private static final SecureRandom RANDOM = new SecureRandom();

    private HttpResponse<String> create(UUID commandId) throws Exception {
        return adminPost(SESSIONS, createBody(commandId, "robotics", "1.0.0"));
    }

    /** Sends two create bodies at the same moment from two threads. */
    private List<HttpResponse<String>> concurrently(String first, String second) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch gate = new CountDownLatch(1);
            List<Future<HttpResponse<String>>> answers = new ArrayList<>();
            for (String body : List.of(first, second)) {
                answers.add(pool.submit(() -> {
                    assertThat(gate.await(WAIT, TimeUnit.SECONDS)).isTrue();
                    return adminPost(SESSIONS, body);
                }));
            }
            gate.countDown();
            return List.of(answers.get(0).get(WAIT, TimeUnit.SECONDS), answers.get(1).get(WAIT, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
            assertThat(pool.awaitTermination(WAIT, TimeUnit.SECONDS)).isTrue();
        }
    }

    private void cancelLiveSession() throws Exception {
        UUID id = jdbc.queryForObject("SELECT id FROM game_sessions WHERE admin_id = ? AND status IN ('LOBBY', 'ACTIVE')",
                UUID.class, admin.id());
        run(id, "cancel", versionInDb(id));
    }

    private long sessionsOfAdmin() {
        return jdbc.queryForObject("SELECT count(*) FROM game_sessions WHERE admin_id = ?", Long.class, admin.id());
    }

    // red when: the live-session check is skipped (the unique index answers with a 500), the rule survives a cancel, or
    // the refused create leaves a row
    @Test
    void I07_secondCreateWhileLive_isActiveSessionExists_afterCancelACreateWorks() throws Exception {
        Created first = newSession();

        problem(create(UUID.randomUUID()), 409, "ACTIVE_SESSION_EXISTS");
        assertThat(sessionsOfAdmin()).isEqualTo(1);

        ok(command(admin, first.id(), "cancel", 0));
        HttpResponse<String> again = create(UUID.randomUUID());

        assertThat(again.statusCode()).as(again.body()).isEqualTo(201);
        assertThat(sessionsOfAdmin()).isEqualTo(2);
    }

    // red when: the service does not retry after the unique index rejected the second insert (the loser answers 500 instead
    // of 409 / the replay), or the same command id creates two sessions
    @Test
    void I08_concurrentCreates_distinctIdsOneWinsOneConflicts_sameIdBothAnswerTheSameSession() throws Exception {
        for (int round = 0; round < 4; round++) {
            List<HttpResponse<String>> answers = concurrently(createBody(UUID.randomUUID(), "robotics", "1.0.0"),
                    createBody(UUID.randomUUID(), "robotics", "1.0.0"));

            List<Integer> statuses = new ArrayList<>(List.of(answers.get(0).statusCode(), answers.get(1).statusCode()));
            statuses.sort(Integer::compare);
            assertThat(statuses).as("round " + round + ": " + answers.get(0).body() + " / " + answers.get(1).body())
                    .containsExactly(201, 409);
            HttpResponse<String> loser = answers.get(0).statusCode() == 409 ? answers.get(0) : answers.get(1);
            problem(loser, 409, "ACTIVE_SESSION_EXISTS");
            assertThat(jdbc.queryForObject("SELECT count(*) FROM game_sessions WHERE admin_id = ? AND status = 'LOBBY'",
                    Long.class, admin.id())).isEqualTo(1);
            cancelLiveSession();
        }

        for (int round = 0; round < 4; round++) {
            UUID commandId = UUID.randomUUID();
            String body = createBody(commandId, "robotics", "1.0.0");
            long before = sessionsOfAdmin();

            List<HttpResponse<String>> answers = concurrently(body, body);

            assertThat(answers.get(0).statusCode()).as("round " + round + ": " + answers.get(0).body()).isEqualTo(201);
            assertThat(answers.get(1).statusCode()).as("round " + round + ": " + answers.get(1).body()).isEqualTo(201);
            assertThat(json(answers.get(1).body()).get("session").get("id").text())
                    .isEqualTo(json(answers.get(0).body()).get("session").get("id").text());
            assertThat(sessionsOfAdmin()).as("one row for one command id").isEqualTo(before + 1);
            cancelLiveSession();
        }
    }

    // red when: an unknown world is caught and answered differently (anything but 404 WORLD_NOT_FOUND), or the pattern of
    // the world key is not validated
    @Test
    void I09_createErrors_unknownWorldIs404_badWorldKeyIs400() throws Exception {
        problem(adminPost(SESSIONS, createBody(UUID.randomUUID(), "no-such-world", "1.0.0")), 404, "WORLD_NOT_FOUND");
        problem(adminPost(SESSIONS, createBody(UUID.randomUUID(), "robotics", "9.9.9")), 404, "WORLD_NOT_FOUND");

        Json invalid = problem(adminPost(SESSIONS, createBody(UUID.randomUUID(), "Bad", "1.0.0")), 400, "VALIDATION_FAILED");

        assertThat(invalid.get("errors").items()).extracting(error -> error.get("field").text()).contains("worldKey");
        assertThat(sessionsOfAdmin()).isZero();
    }

    private UUID insertCancelled(UUID adminId, Instant createdAt) {
        UUID id = UUID.randomUUID();
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < 6; i++) {
            code.append(SessionCodeGenerator.ALPHABET.charAt(RANDOM.nextInt(SessionCodeGenerator.ALPHABET.length())));
        }
        jdbc.update("INSERT INTO game_sessions (id, code, admin_id, world_key, world_version, status, current_stage, "
                        + "session_seed, screen_token_hash, create_command_id, created_at, ended_at, expires_at) "
                        + "VALUES (?, ?, ?, 'robotics', '1.0.0', 'CANCELLED', 0, 1, ?, ?, ?, ?, ?)",
                id, code.toString(), adminId, sha256(id.toString()), UUID.randomUUID(), Timestamp.from(createdAt),
                Timestamp.from(createdAt), Timestamp.from(createdAt.plus(4, ChronoUnit.HOURS)));
        return id;
    }

    // red when: the order is by creation time only (the live session, older than the cancelled ones, drops out of the
    // first 20), more than 20 are returned, the world title is missing, or a session of another admin is listed
    @Test
    void I10_list_liveFirstThenNewest_atMostTwenty_ownSessionsOnly() throws Exception {
        Instant base = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        List<UUID> cancelled = new ArrayList<>();
        for (int minute = 1; minute <= 21; minute++) {
            cancelled.add(insertCancelled(admin.id(), base.plus(minute, ChronoUnit.MINUTES)));
        }
        Created live = newSession();
        Created foreign = newSession(newAdmin());

        Json list = ok(adminGet(SESSIONS));

        List<Json> items = list.get("items").items();
        assertThat(items).hasSize(20);
        List<String> expected = new ArrayList<>();
        expected.add(live.id().toString());
        for (int i = cancelled.size() - 1; i >= 2; i--) {
            expected.add(cancelled.get(i).toString());
        }
        assertThat(items).extracting(item -> item.get("session").get("id").text()).containsExactlyElementsOf(expected);
        assertThat(items.get(0).get("session").get("status").text()).isEqualTo("LOBBY");
        assertThat(items).extracting(item -> item.get("worldTitle").text()).containsOnly("Robotics");
        assertThat(items.get(0).get("createdAt").isNull()).isFalse();
        assertThat(items).extracting(item -> item.get("session").get("id").text()).doesNotContain(foreign.id().toString());
    }
}
