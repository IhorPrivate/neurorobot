package ua.nure.neurorobot.scores;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.sync.dto.PermissionDto;
import ua.nure.neurorobot.sync.dto.PlayerPermissionsDto;
import ua.nure.neurorobot.sync.service.PlayerSnapshotService;

/** Rows C01, C02, C06, C07 and C08: sessions of the real five-level world, walked through the whole back end. */
class FiveLevelSessionIT extends ScoresItSupport {

    private static final String SNAPSHOT = PLAYER + "/me/snapshot";

    @Autowired
    private PlayerSnapshotService snapshots;

    /** A started session with the pupils Ann, Bo and Cy; level 1 is open. */
    private record Class3(Created session, Pupil ann, Pupil bo, Pupil cy) {
    }

    private Class3 startedClass() throws Exception {
        Created session = newSession();
        Pupil ann = join(session, "Ann");
        Pupil bo = join(session, "Bo");
        Pupil cy = join(session, "Cy");
        start(session);
        return new Class3(session, ann, bo, cy);
    }

    private void openLevel(Created session, int level) throws Exception {
        ok(adminPost(SESSIONS + "/" + session.id() + "/unlock",
                unlockBody(UUID.randomUUID(), versionInDb(session.id()), level)));
    }

    /** The bests of one open level: Ann has one on every level, Bo on levels 1 and 3, Cy none. */
    private void settleLevel(Class3 room, int level) {
        switch (level) {
            case 1 -> {
                win(room.ann(), 1, 1, "90.000", "80.000", "85.000", 14);
                win(room.bo(), 1, 1, "60.000", "50.000", "55.000", 20);
            }
            case 2 -> win(room.ann(), 2, 1, "70.000", "60.000", "65.000", 30);
            case 3 -> {
                win(room.ann(), 3, 1, "95.000", "85.000", "90.000", 20);
                win(room.bo(), 3, 1, "80.000", "70.000", "75.000", 30);
            }
            case 4 -> win(room.ann(), 4, 1, "75.000", "65.000", "70.000", 25);
            case 5 -> win(room.ann(), 5, 1, "65.000", "55.000", "60.000", 22);
            default -> throw new IllegalArgumentException("no level " + level);
        }
    }

    /** Settles the bests of level 1, then opens and settles the levels up to {@code last}. */
    private void walkTo(Class3 room, int last) throws Exception {
        settleLevel(room, 1);
        for (int level = 2; level <= last; level++) {
            openLevel(room.session(), level);
            settleLevel(room, level);
        }
    }

    private static JsonNode row(JsonNode rows, UUID participantId) {
        for (JsonNode row : rows) {
            if (participantId.toString().equals(row.path("participantId").asString())) {
                return row;
            }
        }
        throw new AssertionError("no row of " + participantId + " in " + rows);
    }

    private static double overall(JsonNode table, Pupil pupil) {
        return row(table.path("overall"), pupil.id()).path("overallScore").asDouble();
    }

    private static double value(JsonNode table, String nomination, Pupil pupil) {
        return row(table.path(nomination), pupil.id()).path("value").asDouble();
    }

    private JsonNode snapshotOf(Pupil pupil) throws Exception {
        HttpResponse<String> response = playerGet(pupil, SNAPSHOT);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return TREES.readTree(response.body());
    }

    private JsonNode dashboard(Created session) throws Exception {
        HttpResponse<String> response = adminGet(SESSIONS + "/" + session.id() + "/dashboard");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return TREES.readTree(response.body());
    }

    private List<String> stageStatuses(Pupil pupil) {
        return jdbc.queryForList("SELECT status FROM stage_progress WHERE participant_id = ? ORDER BY stage_no", String.class,
                pupil.id());
    }

    private int currentStage(Pupil pupil) {
        return jdbc.queryForObject("SELECT current_stage FROM participant_state WHERE participant_id = ?", Integer.class,
                pupil.id());
    }

    // red when: the sum of the bests is divided by 2 instead of the number of levels run
    @Test
    @DisplayName("C01 a five-level session walked to the final table ranks the sum of the bests over the levels run")
    void C01_fiveLevels_finalTableOverTheLevelsRun() throws Exception {
        Class3 room = startedClass();
        Created session = room.session();
        settleLevel(room, 1);
        openLevel(session, 2);
        settleLevel(room, 2);
        Feed screen = screenFeed(session);
        Feed board = adminFeed(session);
        quiet(screen);
        quiet(board);

        openLevel(session, 3);

        JsonNode unlocked = screen.next(1500);
        assertThat(unlocked).as("a frame after the unlock of level 3").isNotNull();
        assertThat(unlocked.path("data").path("stage").asInt()).isEqualTo(3);
        assertThat(overall(unlocked.path("data"), room.ann())).isEqualTo(50.0);
        assertThat(overall(unlocked.path("data"), room.bo())).isEqualTo(18.333);

        settleLevel(room, 3);
        openLevel(session, 4);
        settleLevel(room, 4);
        openLevel(session, 5);
        settleLevel(room, 5);
        quiet(screen);
        quiet(board);

        finish(session);

        JsonNode screenFrame = screen.next(1500);
        JsonNode adminFrame = board.next(1500);
        assertThat(screenFrame).as("screen frame").isNotNull();
        assertThat(adminFrame).as("admin frame").isNotNull();
        JsonNode stored = storedFinal(session.id());
        assertThat(stored).as("stored final table").isNotNull();
        HttpResponse<String> response = leaderboardAsScreen(session);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(TREES.readTree(response.body())).isEqualTo(stored);
        assertThat(screenFrame.path("data")).isEqualTo(stored);
        assertThat(adminFrame.path("data")).isEqualTo(stored);
        assertThat(stored.path("stage").asInt()).isEqualTo(6);
        assertThat(stored.path("final").asBoolean()).isTrue();
        assertThat(overall(stored, room.ann())).isEqualTo(74.0);
        assertThat(overall(stored, room.bo())).isEqualTo(26.0);
        assertThat(overall(stored, room.cy())).isZero();
        assertThat(value(stored, "quality", room.ann())).isEqualTo(79.0);
        assertThat(value(stored, "quality", room.bo())).isEqualTo(28.0);
        assertThat(value(stored, "speed", room.ann())).isEqualTo(69.0);
        assertThat(value(stored, "speed", room.bo())).isEqualTo(24.0);
        JsonNode rows = stored.path("overall");
        assertThat(row(rows, room.ann().id()).path("completedStages").asInt()).isEqualTo(5);
        assertThat(row(rows, room.bo().id()).path("completedStages").asInt()).isEqualTo(2);
        assertThat(row(rows, room.cy().id()).path("completedStages").asInt()).isZero();
        assertThat(row(rows, room.ann().id()).path("position").asInt()).isEqualTo(1);
        assertThat(row(rows, room.bo().id()).path("position").asInt()).isEqualTo(2);
        assertThat(row(rows, room.cy().id()).path("position").asInt()).isEqualTo(3);
        JsonNode scores = snapshotOf(room.ann()).path("scores");
        assertThat(scores.path("overallScore").asDouble()).isEqualTo(74.0);
        assertThat(scores.path("finalStanding").path("overallPosition").asInt()).isEqualTo(1);
        assertThat(scores.path("finalStanding").path("participantCount").asInt()).isEqualTo(3);
    }

    // red when: the shop asks what is sold whatever the status of the session (items of level 4 stay available)
    @Test
    @DisplayName("C02 a finish after level 3 ranks over three levels, closes levels 1 to 3 and offers nothing in the shop")
    void C02_finishAfterLevelThree_levelsRunAndShopClosed() throws Exception {
        Class3 room = startedClass();
        walkTo(room, 3);

        finish(room.session());

        JsonNode table = storedFinal(room.session().id());
        assertThat(table.path("stage").asInt()).isEqualTo(4);
        assertThat(overall(table, room.ann())).isEqualTo(80.0);
        assertThat(overall(table, room.bo())).isEqualTo(43.333);
        assertThat(value(table, "quality", room.ann())).isEqualTo(85.0);
        assertThat(value(table, "quality", room.bo())).isEqualTo(46.667);

        JsonNode snapshot = snapshotOf(room.ann());
        assertThat(snapshot.path("stage").asInt()).isEqualTo(4);
        assertThat(snapshot.path("attemptsUsed").asInt()).isZero();
        List<String> statuses = new ArrayList<>();
        for (JsonNode stage : snapshot.path("stages")) {
            statuses.add(stage.path("status").asString());
        }
        assertThat(statuses).containsExactly("CLOSED", "CLOSED", "CLOSED", "LOCKED", "LOCKED");

        HttpResponse<String> shop = playerGet(room.ann(), PLAYER + "/shop");
        assertThat(shop.statusCode()).as(shop.body()).isEqualTo(200);
        List<String> keys = new ArrayList<>();
        for (JsonNode item : TREES.readTree(shop.body()).path("items")) {
            keys.add(item.path("key").asString());
            assertThat(item.path("available").asBoolean()).as(item.path("key").asString()).isFalse();
        }
        assertThat(keys).contains("train.starter");
    }

    // red when: the dashboard answers the two counters of levels 1 and 2 as stageSuccessCounts
    @Test
    @DisplayName("C06 the dashboard at level 5 counts the successes of every level")
    void C06_dashboardAtLevelFive_successCountsPerLevel() throws Exception {
        Class3 room = startedClass();
        walkTo(room, 5);

        JsonNode analytics = dashboard(room.session()).path("analytics");

        List<Integer> counts = new ArrayList<>();
        for (JsonNode count : analytics.path("stageSuccessCounts")) {
            counts.add(count.asInt());
        }
        assertThat(counts).containsExactly(2, 1, 2, 1, 1);
        assertThat(analytics.path("stage1SuccessCount").asInt()).isEqualTo(2);
        assertThat(analytics.path("stage2SuccessCount").asInt()).isEqualTo(1);
    }

    // red when: FINISH stores the constant 3
    @Test
    @DisplayName("C07 a finish from a pause during level 4 ranks over four levels")
    void C07_finishFromPauseAtLevelFour() throws Exception {
        Class3 room = startedClass();
        Created session = room.session();
        walkTo(room, 4);
        pause(session.id(), versionInDb(session.id()), "Look at the screen");

        Json finished = run(session.id(), "finish", versionInDb(session.id()));

        assertThat(finished.get("status").text()).isEqualTo("FINISHED");
        assertThat(finished.get("stage").number()).isEqualTo(5);
        assertThat(finished.get("paused").bool()).isFalse();
        JsonNode table = storedFinal(session.id());
        assertThat(table.path("stage").asInt()).isEqualTo(5);
        assertThat(table.path("final").asBoolean()).isTrue();
        assertThat(overall(table, room.ann())).isEqualTo(77.5);
    }

    // red when: the stage of a participant at the end is the constant 3
    @Test
    @DisplayName("C08 a cancel during level 4 closes levels 1 to 4, ranks over them and refuses every action")
    void C08_cancelDuringLevelFour() throws Exception {
        Class3 room = startedClass();
        Created session = room.session();
        walkTo(room, 4);

        Json cancelled = run(session.id(), "cancel", versionInDb(session.id()));

        assertThat(cancelled.get("status").text()).isEqualTo("CANCELLED");
        assertThat(cancelled.get("stage").number()).isEqualTo(4);
        for (Pupil pupil : new Pupil[] {room.ann(), room.bo(), room.cy()}) {
            assertThat(currentStage(pupil)).isEqualTo(5);
            assertThat(stageStatuses(pupil)).containsExactly("CLOSED", "CLOSED", "CLOSED", "CLOSED", "LOCKED");
        }
        JsonNode leaderboard = dashboard(session).path("leaderboard");
        assertThat(leaderboard.path("final").asBoolean()).isFalse();
        assertThat(overall(leaderboard, room.ann())).isEqualTo(77.5);
        // the cancel revokes the pupil's cookie, so the permissions are read from the service behind the snapshot route
        PlayerPermissionsDto permissions = snapshots.getPlayerSnapshot(room.ann().id()).permissions();
        List<PermissionDto> all = List.of(permissions.canEditArchitecture(), permissions.canEditWeights(),
                permissions.canTrain(), permissions.canBuy(), permissions.canStartAttempt());
        assertThat(all).extracting(permission -> permission.allowed()).containsOnly(false);
        assertThat(all).extracting(permission -> permission.reason()).containsOnly(ProblemCode.SESSION_FINISHED);
    }
}
