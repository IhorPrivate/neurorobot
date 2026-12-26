package ua.nure.neurorobot.sessions;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Rows I01 and I02: the whole life of a session through the REST routes, and what it leaves in the journal. */
class SessionLifecycleIT extends SessionItSupport {

    /** Create, start, pause with a message, resume, unlock 2, finish: the answer of every step. */
    private List<Json> lifecycle() throws Exception {
        HttpResponse<String> created = adminPost(SESSIONS, createBody(UUID.randomUUID(), "robotics", "1.1.0"));
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        Json session = json(created.body()).get("session");
        UUID id = UUID.fromString(session.get("id").text());
        return List.of(session,
                run(id, "start", 0),
                pause(id, 1, "Look at the screen"),
                run(id, "resume", 2),
                unlock(id, 3),
                run(id, "finish", 4));
    }

    // red when: a step answers another status, stage or version, START does not set startedAt, FINISH does not set
    // endedAt, the pause message is kept after the resume, the code leaves the alphabet, the screen URL carries no token,
    // or one of the six control rows is missing
    @Test
    void I01_lifecycle_createStartPauseResumeUnlockFinish_statusesStagesVersionsAndSixControlRows() throws Exception {
        HttpResponse<String> created = adminPost(SESSIONS, createBody(UUID.randomUUID(), "robotics", "1.1.0"));
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        Json body = json(created.body());
        Json lobby = body.get("session");
        UUID id = UUID.fromString(lobby.get("id").text());
        assertThat(lobby.get("code").text()).matches("^[A-HJ-NP-Z2-9]{6}$");
        assertThat(lobby.get("status").text()).isEqualTo("LOBBY");
        assertThat(lobby.get("stage").number()).isZero();
        assertThat(lobby.get("version").number()).isZero();
        assertThat(lobby.get("paused").bool()).isFalse();
        assertThat(lobby.get("startedAt").isNull()).isTrue();
        assertThat(body.get("screenToken").text()).hasSizeGreaterThanOrEqualTo(32);
        assertThat(body.get("screenUrl").text()).endsWith("/screen/" + id + "#token=" + body.get("screenToken").text());
        assertThat(body.get("joinUrl").text()).endsWith("/player/join?code=" + lobby.get("code").text());

        Json started = run(id, "start", 0);
        assertThat(started.get("status").text()).isEqualTo("ACTIVE");
        assertThat(started.get("stage").number()).isEqualTo(1);
        assertThat(started.get("version").number()).isEqualTo(1);
        assertThat(started.get("startedAt").isNull()).as("startedAt after START").isFalse();

        Json paused = pause(id, 1, "Look at the screen");
        assertThat(paused.get("paused").bool()).isTrue();
        assertThat(paused.get("pauseMessage").text()).isEqualTo("Look at the screen");
        assertThat(paused.get("version").number()).isEqualTo(2);
        assertThat(paused.get("stage").number()).isEqualTo(1);

        Json resumed = run(id, "resume", 2);
        assertThat(resumed.get("paused").bool()).isFalse();
        assertThat(resumed.get("pauseMessage").isNull()).isTrue();
        assertThat(resumed.get("version").number()).isEqualTo(3);

        Json unlocked = unlock(id, 3);
        assertThat(unlocked.get("stage").number()).isEqualTo(2);
        assertThat(unlocked.get("status").text()).isEqualTo("ACTIVE");
        assertThat(unlocked.get("version").number()).isEqualTo(4);

        Json finished = run(id, "finish", 4);
        assertThat(finished.get("status").text()).isEqualTo("FINISHED");
        assertThat(finished.get("stage").number()).isEqualTo(3);
        assertThat(finished.get("version").number()).isEqualTo(5);
        assertThat(finished.get("endedAt").isNull()).as("endedAt after FINISH").isFalse();
        assertThat(finished.get("paused").bool()).isFalse();

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT event_type, session_version FROM session_control_events WHERE session_id = ? ORDER BY id", id);
        assertThat(rows).extracting(row -> row.get("event_type"))
                .containsExactly("CREATE", "START", "PAUSE", "RESUME", "UNLOCK", "FINISH");
        assertThat(rows).extracting(row -> ((Number) row.get("session_version")).longValue()).containsExactly(0L, 1L, 2L, 3L, 4L, 5L);
        assertThat(versionInDb(id)).isEqualTo(5L);
    }

    // red when: a session event is not published (UNLOCK publishes no StageUnlocked, so stage1_completed is missing), the
    // journal type or actor of a row is wrong, or an event is journalled twice
    @Test
    void I02_lifecycle_journalHoldsTheSixSessionEventsWithActorAdmin() throws Exception {
        UUID id = UUID.fromString(lifecycle().get(0).get("id").text());

        List<String> types = journalTypes(id).stream().filter(t -> t.startsWith("session_") || t.startsWith("stage")).toList();

        assertThat(types).containsExactly("session_created", "session_started", "session_paused", "session_resumed",
                "stage1_completed", "session_finished");
        List<String> actors = jdbc.queryForList(
                "SELECT actor FROM game_events WHERE session_id = ? AND (event_type LIKE 'session\\_%' OR event_type LIKE 'stage%') ORDER BY id",
                String.class, id);
        assertThat(actors).hasSize(6).containsOnly("ADMIN");
    }

    // red when: UNLOCK stores the constant 2, or the last level of the manifest is not the bound of the unlock
    @Test
    void I03_C03_realWorld_unlockUpToTheLastLevel_thenFinish() throws Exception {
        Created session = newSession();
        UUID id = session.id();
        String unlockPath = SESSIONS + "/" + id + "/unlock";
        run(id, "start", versionInDb(id));
        for (int level = 2; level <= 5; level++) {
            Json unlocked = ok(adminPost(unlockPath, unlockBody(UUID.randomUUID(), versionInDb(id), level)));
            assertThat(unlocked.get("stage").number()).isEqualTo(level);
        }

        Json aboveTheBound = problem(adminPost(unlockPath, unlockBody(UUID.randomUUID(), versionInDb(id), 6)), 400,
                "VALIDATION_FAILED");
        assertThat(aboveTheBound.get("errors").items()).extracting(error -> error.get("field").text()).contains("stage");
        problem(adminPost(unlockPath, unlockBody(UUID.randomUUID(), versionInDb(id), 5)), 409, "ILLEGAL_TRANSITION");

        Json finished = run(id, "finish", versionInDb(id));

        assertThat(finished.get("stage").number()).isEqualTo(6);
        assertThat(journalTypes(id).stream().filter(t -> t.startsWith("session_") || t.startsWith("stage")).toList())
                .containsExactly("session_created", "session_started", "stage1_completed", "stage2_completed",
                        "stage3_completed", "stage4_completed", "session_finished");
    }
}
