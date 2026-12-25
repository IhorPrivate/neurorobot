package ua.nure.neurorobot.scores;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import tools.jackson.databind.JsonNode;
import ua.nure.neurorobot.scores.service.SettledAttempt;

/** Rows I03, I04 and I12 to I14: when a live or a final table goes out over the socket, and when none does. */
class LeaderboardPublicationIT extends ScoresItSupport {

    private static JsonNode row(JsonNode data, UUID participantId) {
        for (JsonNode row : data.path("overall")) {
            if (participantId.toString().equals(row.path("participantId").asString())) {
                return row;
            }
        }
        throw new AssertionError("no row of " + participantId + " in " + data);
    }

    @Test
    @DisplayName("I03 10 settles within 200 ms give exactly one leaderboard.updated within 1.5 s (version + 1, all rows), none in the next 800 ms; a later settle gives one more (version + 2)")
    void tenSettles_oneFrame_thenOneMoreForALaterSettle() throws Exception {
        // red when a frame is published on every request (ten frames, versions + 1 to + 10)
        Created session = newSession();
        List<Pupil> pupils = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            pupils.add(join(session, "Pupil" + i));
        }
        start(session);
        Feed screen = screenFeed(session);
        // a first settle warms the path (classes, statements), so the ten below fit into the window
        win(pupils.get(10), 1, 1, "40.000", "40.000", "40.000", 30);
        quiet(screen);
        long before = leaderboardVersionInDb(session.id());
        List<SettledAttempt> attempts = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            attempts.add(winning(pupils.get(i), 1, 1, "80.000", "70.000", String.format("%d.000", 60 + i), 10 + i));
        }
        ExecutorService pool = Executors.newFixedThreadPool(attempts.size());
        CountDownLatch gate = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        for (SettledAttempt attempt : attempts) {
            futures.add(pool.submit(() -> {
                gate.await();
                return settle(attempt);
            }));
        }
        long startedAt = System.nanoTime();
        gate.countDown();
        for (Future<?> future : futures) {
            future.get(WAIT, TimeUnit.SECONDS);
        }
        pool.shutdownNow();
        assertThat(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt)).as("the ten settles take").isLessThan(400);

        JsonNode frame = screen.next(1500);

        assertThat(frame).as("one frame within 1.5 s; version in the database moved by "
                + (leaderboardVersionInDb(session.id()) - before)).isNotNull();
        JsonNode data = frame.path("data");
        assertThat(data.path("version").asLong()).isEqualTo(before + 1);
        assertThat(data.path("overall").size()).isEqualTo(11);
        for (int i = 0; i < 10; i++) {
            assertThat(row(data, pupils.get(i).id()).path("completedStages").asInt()).as("pupil " + i).isEqualTo(1);
        }
        assertThat(screen.next(800)).as("no second frame in the next 800 ms").isNull();
        assertThat(leaderboardVersionInDb(session.id())).isEqualTo(before + 1);

        win(pupils.get(0), 1, 2, "99.000", "99.000", "99.000", 8);

        JsonNode next = screen.next(1500);
        assertThat(next).as("one more frame for a later settle").isNotNull();
        assertThat(next.path("data").path("version").asLong()).isEqualTo(before + 2);
        assertThat(row(next.path("data"), pupils.get(0).id()).path("overallScore").asDouble()).isEqualTo(99.0);
    }

    @Test
    @DisplayName("I04 a publication requested and then finishSession before the flush: the screen gets only the final frame; leaderboard_version is its version; GET returns it")
    void requestedThenFinished_onlyTheFinalFrame() throws Exception {
        // red when the flush skips the check for a final table (a live frame with a version above the final one follows)
        Created session = newSession();
        Pupil pupil = join(session, "Pupil1");
        start(session);
        Feed screen = screenFeed(session);
        quiet(screen);

        win(pupil, 1, 1, "80.000", "70.000", "75.000", 12);
        finish(session);

        JsonNode frame = screen.next(1500);
        assertThat(frame).as("the final frame").isNotNull();
        JsonNode data = frame.path("data");
        assertThat(data.path("final").asBoolean()).isTrue();
        assertThat(data.path("preliminary").asBoolean()).isFalse();
        assertThat(data.path("version").asLong()).isEqualTo(leaderboardVersionInDb(session.id()));
        assertThat(screen.collect(1200)).as("no live frame after the final one").isEmpty();
        assertThat(leaderboardVersionInDb(session.id())).isEqualTo(data.path("version").asLong());
        JsonNode got = TREES.readTree(leaderboardAsScreen(session).body());
        assertThat(got.path("final").asBoolean()).isTrue();
        assertThat(got.path("version").asLong()).isEqualTo(data.path("version").asLong());
        assertThat(row(got, pupil.id()).path("completedStages").asInt()).isEqualTo(1);
    }

    @Test
    @DisplayName("I12 B21 a join gives a frame with the new row (0.000, shared last place), the start gives stage 1, the unlock gives stage 2 with the stage-1 bests kept")
    void joinStartUnlock_eachPublishesATable() throws Exception {
        // red when ParticipantJoined has no listener (no frame after the join)
        Created session = newSession();
        Feed screen = screenFeed(session);
        quiet(screen);
        long version = leaderboardVersionInDb(session.id());

        Pupil ann = join(session, "Ann");
        JsonNode afterFirstJoin = screen.next(1500);
        assertThat(afterFirstJoin).as("a frame after the first join").isNotNull();
        assertThat(afterFirstJoin.path("data").path("version").asLong()).isEqualTo(version + 1);
        assertThat(afterFirstJoin.path("data").path("overall").size()).isEqualTo(1);
        assertThat(row(afterFirstJoin.path("data"), ann.id()).path("overallScore").asDouble()).isZero();

        Pupil bo = join(session, "Bo");
        JsonNode afterSecondJoin = screen.next(1500);
        assertThat(afterSecondJoin).as("a frame after the second join").isNotNull();
        JsonNode joined = afterSecondJoin.path("data");
        assertThat(joined.path("version").asLong()).isEqualTo(version + 2);
        assertThat(joined.path("overall").size()).isEqualTo(2);
        assertThat(row(joined, ann.id()).path("position").asInt()).isEqualTo(1);
        assertThat(row(joined, bo.id()).path("position").asInt()).as("shared last place").isEqualTo(1);
        assertThat(joined.path("quality").size()).isZero();

        start(session);
        JsonNode started = screen.next(1500);
        assertThat(started).as("a frame after the start").isNotNull();
        assertThat(started.path("data").path("stage").asInt()).isEqualTo(1);
        assertThat(started.path("data").path("version").asLong()).isEqualTo(version + 3);

        win(ann, 1, 1, "90.000", "80.000", "85.000", 14);
        JsonNode scored = screen.next(1500);
        assertThat(scored).as("a frame after the settle").isNotNull();
        assertThat(row(scored.path("data"), ann.id()).path("position").asInt()).isEqualTo(1);
        assertThat(row(scored.path("data"), ann.id()).path("overallScore").asDouble()).isEqualTo(85.0);
        assertThat(row(scored.path("data"), bo.id()).path("position").asInt()).isEqualTo(2);

        unlock(session.id(), versionInDb(session.id()));
        JsonNode unlocked = screen.next(1500);
        assertThat(unlocked).as("a frame after the unlock").isNotNull();
        JsonNode table = unlocked.path("data");
        assertThat(table.path("stage").asInt()).isEqualTo(2);
        assertThat(table.path("final").asBoolean()).isFalse();
        assertThat(row(table, ann.id()).path("completedStages").asInt()).as("the stage-1 best is kept").isEqualTo(1);
        assertThat(row(table, ann.id()).path("overallScore").asDouble()).isEqualTo(42.5);
        assertThat(row(table, ann.id()).path("stageScores").size()).isEqualTo(1);
    }

    @Test
    @DisplayName("I13 pause and resume publish nothing; a cancel with a publication pending sends no frame and leaves the version")
    void pauseResumeCancel_publishNothing() throws Exception {
        // red when the flush skips the status check of step 1 (the cancelled session would still publish a table)
        Created session = newSession();
        Pupil pupil = join(session, "Pupil1");
        start(session);
        Feed screen = screenFeed(session);
        quiet(screen);
        long version = leaderboardVersionInDb(session.id());

        pause(session.id(), versionInDb(session.id()), "Eyes on me");
        run(session.id(), "resume", versionInDb(session.id()));
        assertThat(screen.next(1200)).as("pause and resume publish no table").isNull();
        assertThat(leaderboardVersionInDb(session.id())).isEqualTo(version);

        // the cancel may close the screen's socket, so the frame alone could not show a flush that ran: the journal
        // row (written by announce) and the teacher's board are read as well
        Feed board = adminFeed(session);
        quiet(board);
        int liveRows = liveJournalRows(session.id());
        win(pupil, 1, 1, "80.000", "70.000", "75.000", 12);
        run(session.id(), "cancel", versionInDb(session.id()));

        assertThat(screen.next(1500)).as("no frame for a cancelled session").isNull();
        assertThat(board.next(100)).as("no frame on the teacher's board").isNull();
        assertThat(liveJournalRows(session.id())).as("no live table announced for a cancelled session").isEqualTo(liveRows);
        assertThat(leaderboardVersionInDb(session.id())).isEqualTo(version);
    }

    @Test
    @DisplayName("I14 a settle transaction that throws after updateBest leaves no best row and sends no frame")
    void settleThatFailsAfterUpdateBest_leavesNothing() throws Exception {
        // red when the publication is scheduled before the commit (a frame follows although the settle rolled back)
        Created session = newSession();
        Pupil pupil = join(session, "Pupil1");
        start(session);
        Feed screen = screenFeed(session);
        quiet(screen);
        long version = leaderboardVersionInDb(session.id());
        SettledAttempt attempt = winning(pupil, 1, 1, "80.000", "70.000", "75.000", 12);

        assertThatThrownBy(() -> settleAndFail(attempt)).isInstanceOf(IllegalStateException.class);

        assertThat(bestRows(pupil.id())).isEmpty();
        assertThat(screen.next(1500)).as("no frame for a rolled-back settle").isNull();
        assertThat(leaderboardVersionInDb(session.id())).isEqualTo(version);
        HttpResponse<String> table = leaderboardAsScreen(session);
        assertThat(TREES.readTree(table.body()).path("overall").get(0).path("completedStages").asInt()).isZero();
    }
}
