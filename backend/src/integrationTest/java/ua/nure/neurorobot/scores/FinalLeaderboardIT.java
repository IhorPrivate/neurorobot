package ua.nure.neurorobot.scores;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.JsonNode;

/** Rows I05, I06 and I15: the table frozen in the finishing transaction. */
@Import(ScoresItConfig.class)
class FinalLeaderboardIT extends ScoresItSupport {

    @Test
    @DisplayName("I05 B19 finishSession stores the final table once; the stored JSON, GET, the screen frame and the admin frame are the same table; one journal row with finalTable true")
    void finish_storedTableEqualsGetAndBothFrames() throws Exception {
        // red when the table is frozen in an after-commit listener (the stored JSON would be missing from the finish response and GET)
        Created session = newSession();
        Pupil ann = join(session, "Ann");
        Pupil bo = join(session, "Bo");
        Pupil cy = join(session, "Cy");
        start(session);
        unlock(session.id(), versionInDb(session.id()));
        win(ann, 1, 1, "90.000", "80.000", "85.000", 14);
        win(ann, 2, 1, "70.000", "60.000", "65.000", 30);
        win(bo, 1, 1, "60.000", "50.000", "55.000", 20);
        Feed screen = screenFeed(session);
        Feed board = adminFeed(session);
        quiet(screen);
        quiet(board);
        long before = leaderboardVersionInDb(session.id());
        assertThat(storedFinal(session.id())).isNull();

        finish(session);

        JsonNode screenFrame = screen.next(1500);
        JsonNode adminFrame = board.next(1500);
        assertThat(screenFrame).as("screen frame").isNotNull();
        assertThat(adminFrame).as("admin frame").isNotNull();
        JsonNode stored = storedFinal(session.id());
        assertThat(stored).as("stored final table").isNotNull();
        HttpResponse<String> first = leaderboardAsScreen(session);
        HttpResponse<String> second = leaderboardAsScreen(session);
        assertThat(first.statusCode()).as(first.body()).isEqualTo(200);
        assertThat(second.body()).as("GET twice is identical").isEqualTo(first.body());
        JsonNode got = TREES.readTree(first.body());
        assertThat(got).isEqualTo(stored);
        assertThat(screenFrame.path("data")).isEqualTo(stored);
        assertThat(adminFrame.path("data")).isEqualTo(stored);
        assertThat(stored.path("final").asBoolean()).isTrue();
        assertThat(stored.path("preliminary").asBoolean()).isFalse();
        assertThat(stored.path("stage").asInt()).isEqualTo(3);
        assertThat(stored.path("version").asLong()).isEqualTo(before + 1);
        assertThat(leaderboardVersionInDb(session.id())).isEqualTo(before + 1);
        assertThat(stored.path("overall").size()).isEqualTo(3);
        assertThat(stored.path("overall").get(0).path("participantId").asString()).isEqualTo(ann.id().toString());
        assertThat(stored.path("overall").get(0).path("overallScore").asDouble()).isEqualTo(75.0);
        assertThat(stored.path("overall").get(2).path("participantId").asString()).isEqualTo(cy.id().toString());
        assertThat(stored.path("quality").size()).as("only pupils with a success").isEqualTo(2);
        assertThat(finalJournalRows(session.id())).isEqualTo(1);
        assertThat(screen.collect(900)).as("no further frame").isEmpty();
    }

    @Test
    @DisplayName("I06 a listener at order 61 that throws rolls the finish back: status ACTIVE, no final table, no final frame, the version as before")
    void listenerAfterTheFreeze_throws_theFinishIsRolledBack() throws Exception {
        // red when freezeFinal runs in a REQUIRES_NEW transaction (the table would stay stored and announced)
        Created session = newSession();
        Pupil pupil = join(session, "Pupil1");
        start(session);
        win(pupil, 1, 1, "80.000", "70.000", "75.000", 12);
        Feed screen = screenFeed(session);
        quiet(screen);
        long version = leaderboardVersionInDb(session.id());
        long sessionVersion = versionInDb(session.id());
        ScoresItConfig.FAIL_ON_FINISH.add(session.id());
        try {
            HttpResponse<String> failed = command(admin, session.id(), "finish", sessionVersion);

            problem(failed, 500, "INTERNAL_ERROR");
            assertThat(statusInDb(session.id())).isEqualTo("ACTIVE");
            assertThat(storedFinal(session.id())).isNull();
            assertThat(leaderboardVersionInDb(session.id())).isEqualTo(version);
            assertThat(screen.next(1500)).as("no final frame").isNull();
            assertThat(finalJournalRows(session.id())).isZero();
        } finally {
            ScoresItConfig.FAIL_ON_FINISH.remove(session.id());
        }

        run(session.id(), "finish", versionInDb(session.id()));

        assertThat(storedFinal(session.id())).as("the retry freezes the table").isNotNull();
        assertThat(leaderboardVersionInDb(session.id())).isEqualTo(version + 1);
    }

    @Test
    @DisplayName("I15 a replayed finishSession and a GET after it store nothing more and send no second final frame")
    void replayedFinishAndGet_sendNoSecondFinalFrame() throws Exception {
        // red when sessionLeaderboard announces the table it returns (GET would send a frame)
        Created session = newSession();
        Pupil pupil = join(session, "Pupil1");
        start(session);
        win(pupil, 1, 1, "80.000", "70.000", "75.000", 12);
        Feed screen = screenFeed(session);
        quiet(screen);
        UUID commandId = UUID.randomUUID();
        long sessionVersion = versionInDb(session.id());
        String path = SESSIONS + "/" + session.id() + "/finish";

        ok(adminPost(path, commandBody(commandId, sessionVersion)));

        JsonNode finalFrame = screen.next(1500);
        assertThat(finalFrame).as("the final frame").isNotNull();
        assertThat(finalFrame.path("data").path("final").asBoolean()).isTrue();
        long version = leaderboardVersionInDb(session.id());
        JsonNode stored = storedFinal(session.id());
        int journal = finalJournalRows(session.id());

        HttpResponse<String> replay = adminPost(path, commandBody(commandId, sessionVersion));
        assertThat(ok(replay).get("status").text()).isEqualTo("FINISHED");
        assertThat(replay.headers().firstValue("Idempotent-Replay")).contains("true");
        assertThat(leaderboardAsScreen(session).statusCode()).isEqualTo(200);
        assertThat(leaderboardAsScreen(session).statusCode()).isEqualTo(200);

        assertThat(screen.collect(1200)).as("no second final frame").isEmpty();
        assertThat(leaderboardVersionInDb(session.id())).isEqualTo(version);
        assertThat(storedFinal(session.id())).isEqualTo(stored);
        assertThat(finalJournalRows(session.id())).isEqualTo(journal).isEqualTo(1);
    }
}
