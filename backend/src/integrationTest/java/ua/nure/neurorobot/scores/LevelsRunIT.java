package ua.nure.neurorobot.scores;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** Rows B20, B22 and B23: the number of levels run through the finish and the cancel of a session. */
class LevelsRunIT extends ScoresItSupport {

    private static JsonNode row(JsonNode rows, UUID participantId) {
        for (JsonNode row : rows) {
            if (participantId.toString().equals(row.path("participantId").asString())) {
                return row;
            }
        }
        throw new AssertionError("no row of " + participantId + " in " + rows);
    }

    private JsonNode table(Created session) throws Exception {
        HttpResponse<String> response = leaderboardAsScreen(session);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return TREES.readTree(response.body());
    }

    private JsonNode dashboard(Created session) throws Exception {
        HttpResponse<String> response = adminGet(SESSIONS + "/" + session.id() + "/dashboard");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return TREES.readTree(response.body());
    }

    private JsonNode scoresOf(Pupil pupil) throws Exception {
        HttpResponse<String> snapshot = playerGet(pupil, PLAYER + "/me/snapshot");
        assertThat(snapshot.statusCode()).as(snapshot.body()).isEqualTo(200);
        return TREES.readTree(snapshot.body()).path("scores");
    }

    private static void assertValues(JsonNode table, Pupil ann, Pupil bo) {
        assertThat(row(table.path("overall"), ann.id()).path("overallScore").asDouble()).isEqualTo(85.0);
        assertThat(row(table.path("overall"), bo.id()).path("overallScore").asDouble()).isEqualTo(55.0);
        assertThat(row(table.path("quality"), ann.id()).path("value").asDouble()).isEqualTo(90.0);
        assertThat(row(table.path("quality"), bo.id()).path("value").asDouble()).isEqualTo(60.0);
        assertThat(row(table.path("speed"), ann.id()).path("value").asDouble()).isEqualTo(80.0);
        assertThat(row(table.path("speed"), bo.id()).path("value").asDouble()).isEqualTo(50.0);
    }

    // red when: the sum of the bests is divided by 2 while one level was run
    @Test
    @DisplayName("B20 a finish during level 1 ranks over that level: the values are the same before and after it")
    void B20_finishDuringLevelOne_valuesAreThoseOfTheLevel() throws Exception {
        Created session = newSession();
        Pupil ann = join(session, "Ann");
        Pupil bo = join(session, "Bo");
        join(session, "Cy");
        start(session);
        win(ann, 1, 1, "90.000", "80.000", "85.000", 14);
        win(bo, 1, 1, "60.000", "50.000", "55.000", 20);

        JsonNode before = table(session);

        assertThat(before.path("stage").asInt()).isEqualTo(1);
        assertThat(before.path("preliminary").asBoolean()).isTrue();
        assertValues(before, ann, bo);
        assertThat(scoresOf(ann).path("overallScore").asDouble()).isEqualTo(85.0);

        finish(session);

        JsonNode after = table(session);
        assertThat(after.path("stage").asInt()).isEqualTo(2);
        assertThat(after.path("final").asBoolean()).isTrue();
        assertValues(after, ann, bo);
        JsonNode scores = scoresOf(ann);
        assertThat(scores.path("overallScore").asDouble()).isEqualTo(85.0);
        assertThat(scores.path("finalStanding").path("overallPosition").asInt()).isEqualTo(1);
        assertThat(scores.path("finalStanding").path("participantCount").asInt()).isEqualTo(3);
    }

    // red when: the sum of the bests is divided by 2 while one level was run
    @Test
    @DisplayName("B22 a cancel during level 1 keeps the level as the levels run")
    void B22_cancelDuringLevelOne_dashboardRanksOverOneLevel() throws Exception {
        Created session = newSession();
        Pupil ann = join(session, "Ann");
        start(session);
        win(ann, 1, 1, "90.000", "80.000", "85.000", 14);

        run(session.id(), "cancel", versionInDb(session.id()));

        JsonNode leaderboard = dashboard(session).path("leaderboard");
        assertThat(leaderboard.path("final").asBoolean()).isFalse();
        assertThat(leaderboard.path("stage").asInt()).isEqualTo(1);
        assertThat(row(leaderboard.path("overall"), ann.id()).path("overallScore").asDouble()).isEqualTo(85.0);
    }

    // red when: the line that returns 0.000 while no level was run is removed (the dashboard answers 500)
    @Test
    @DisplayName("B23 a session cancelled in the lobby has a dashboard with every overall 0.000 and empty nominations")
    void B23_cancelInTheLobby_dashboardAnswersWithZeros() throws Exception {
        Created session = newSession();
        Pupil ann = join(session, "Ann");
        Pupil bo = join(session, "Bo");

        run(session.id(), "cancel", versionInDb(session.id()));

        JsonNode leaderboard = dashboard(session).path("leaderboard");
        assertThat(leaderboard.path("overall").size()).isEqualTo(2);
        assertThat(row(leaderboard.path("overall"), ann.id()).path("overallScore").asDouble()).isZero();
        assertThat(row(leaderboard.path("overall"), bo.id()).path("overallScore").asDouble()).isZero();
        assertThat(leaderboard.path("quality").size()).isZero();
        assertThat(leaderboard.path("speed").size()).isZero();
    }
}
