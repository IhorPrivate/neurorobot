package ua.nure.neurorobot.scores;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/** Rows I09 to I11: scores seen by the player snapshot (07), the dashboard (06) and a real run (10). */
class ScoresCrossModuleIT extends ScoresItSupport {

    private static final String SNAPSHOT = PLAYER + "/me/snapshot";

    private static String dashboardPath(UUID sessionId) {
        return SESSIONS + "/" + sessionId + "/dashboard";
    }

    private static JsonNode byParticipant(JsonNode rows, UUID participantId, String idField) {
        for (JsonNode row : rows) {
            JsonNode id = "participant.participantId".equals(idField) ? row.path("participant").path("participantId") : row.path(idField);
            if (participantId.toString().equals(id.asString())) {
                return row;
            }
        }
        throw new AssertionError("no row of " + participantId + " in " + rows);
    }

    private JsonNode scoresOf(Pupil pupil) throws Exception {
        HttpResponse<String> snapshot = playerGet(pupil, SNAPSHOT);
        assertThat(snapshot.statusCode()).as(snapshot.body()).isEqualTo(200);
        return TREES.readTree(snapshot.body()).path("scores");
    }

    @Test
    @DisplayName("I09 B24 the player snapshot answers 200 with real scores; after the finish finalStanding equals the pupil's places in the frozen table")
    void playerSnapshot_realScores_finalStandingFromTheFrozenTable() throws Exception {
        // red when finalStanding is filled from the live table (it would not be null before the finish)
        Created session = newSession();
        Pupil ann = join(session, "Ann");
        Pupil bo = join(session, "Bo");
        Pupil cy = join(session, "Cy");
        start(session);
        unlock(session.id(), versionInDb(session.id()));
        Played annOne = win(ann, 1, 1, "90.000", "80.000", "85.000", 14);
        Played annTwo = win(ann, 2, 1, "70.000", "60.000", "65.000", 30);
        win(bo, 1, 1, "60.000", "50.000", "55.000", 20);

        JsonNode before = scoresOf(ann);

        assertThat(before.path("stages").size()).isEqualTo(2);
        assertThat(before.path("stages").get(0).path("stageNo").asInt()).isEqualTo(1);
        assertThat(before.path("stages").get(0).path("attemptId").asString()).isEqualTo(annOne.attemptId().toString());
        assertThat(before.path("stages").get(1).path("attemptId").asString()).isEqualTo(annTwo.attemptId().toString());
        assertThat(before.path("stages").get(0).path("combined").asDouble()).isEqualTo(85.0);
        assertThat(before.path("overallScore").asDouble()).isEqualTo(75.0);
        assertThat(before.path("finalStanding").isNull()).as("no standing before the finish").isTrue();
        assertThat(scoresOf(cy).path("stages").size()).isZero();
        assertThat(scoresOf(cy).path("overallScore").asDouble()).isZero();

        finish(session);

        JsonNode table = TREES.readTree(leaderboardAsScreen(session).body());
        assertThat(byParticipant(table.path("overall"), ann.id(), "participantId").path("overallScore").asDouble()).isEqualTo(75.0);
        for (Pupil pupil : new Pupil[] {ann, bo, cy}) {
            JsonNode standing = scoresOf(pupil).path("finalStanding");
            JsonNode overall = byParticipant(table.path("overall"), pupil.id(), "participantId");
            assertThat(standing.path("participantCount").asInt()).isEqualTo(3);
            assertThat(standing.path("overallPosition").asInt()).isEqualTo(overall.path("position").asInt());
            for (String nomination : new String[] {"quality", "speed"}) {
                JsonNode listed = null;
                for (JsonNode row : table.path(nomination)) {
                    if (pupil.id().toString().equals(row.path("participantId").asString())) {
                        listed = row;
                    }
                }
                JsonNode position = standing.path(nomination + "Position");
                if (listed == null) {
                    assertThat(position.isNull()).as(nomination + " position of a pupil without a success").isTrue();
                } else {
                    assertThat(position.asInt()).as(nomination).isEqualTo(listed.path("position").asInt());
                }
            }
        }
        assertThat(scoresOf(ann).path("finalStanding").path("overallPosition").asInt()).isEqualTo(1);
        assertThat(scoresOf(bo).path("finalStanding").path("overallPosition").asInt()).isEqualTo(2);
        assertThat(scoresOf(cy).path("finalStanding").path("overallPosition").asInt()).isEqualTo(3);
        assertThat(scoresOf(cy).path("finalStanding").path("qualityPosition").isNull()).isTrue();
    }

    @Test
    @DisplayName("I10 B24 the dashboard's leaderboard equals GET; its rows carry the stage scores and the overall score of the bests; stage1SuccessCount follows them")
    void dashboard_followsTheBests() throws Exception {
        // red when the dashboard reads a fallback instead of the real scores (empty stage scores, zero overall score)
        Created session = newSession();
        Pupil ann = join(session, "Ann");
        Pupil bo = join(session, "Bo");
        Pupil cy = join(session, "Cy");
        start(session);
        unlock(session.id(), versionInDb(session.id()));
        Feed screen = screenFeed(session);
        win(ann, 1, 1, "90.000", "80.000", "85.000", 14);
        win(ann, 2, 1, "70.000", "60.000", "65.000", 30);
        win(bo, 1, 1, "60.000", "50.000", "55.000", 20);
        quiet(screen);

        HttpResponse<String> response = adminGet(dashboardPath(session.id()));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        JsonNode dashboard = TREES.readTree(response.body());
        ObjectNode shown = ((ObjectNode) dashboard.path("leaderboard")).deepCopy();
        ObjectNode served = ((ObjectNode) TREES.readTree(leaderboardAsScreen(session).body())).deepCopy();
        shown.remove("generatedAt");
        served.remove("generatedAt");

        assertThat(shown).isEqualTo(served);
        assertThat(shown.path("version").asLong()).isEqualTo(leaderboardVersionInDb(session.id()));
        JsonNode rows = dashboard.path("participants");
        JsonNode annRow = byParticipant(rows, ann.id(), "participant.participantId");
        assertThat(annRow.path("stageScores").size()).isEqualTo(2);
        assertThat(annRow.path("stageScores").get(1).path("combined").asDouble()).isEqualTo(65.0);
        assertThat(annRow.path("overallScore").asDouble()).isEqualTo(75.0);
        JsonNode boRow = byParticipant(rows, bo.id(), "participant.participantId");
        assertThat(boRow.path("stageScores").size()).isEqualTo(1);
        assertThat(boRow.path("overallScore").asDouble()).isEqualTo(27.5);
        JsonNode cyRow = byParticipant(rows, cy.id(), "participant.participantId");
        assertThat(cyRow.path("stageScores").size()).isZero();
        assertThat(cyRow.path("overallScore").asDouble()).isZero();
        assertThat(dashboard.path("analytics").path("stage1SuccessCount").asInt()).isEqualTo(2);
        assertThat(dashboard.path("analytics").path("stage2SuccessCount").asInt()).isEqualTo(1);
        JsonNode counts = dashboard.path("analytics").path("stageSuccessCounts");
        assertThat(counts.size()).isEqualTo(dashboard.path("world").path("levels").size());
        assertThat(counts.get(0).asInt()).isEqualTo(2);
        assertThat(counts.get(1).asInt()).isEqualTo(1);
        for (int i = 2; i < counts.size(); i++) {
            assertThat(counts.get(i).asInt()).as("level " + (i + 1)).isZero();
        }
    }

    @Test
    @DisplayName("I11 a real run with the reference model: a best row, attempt.finished and the list say best, a screen frame carries the score; an identical second run is not a new best")
    void realRun_referenceModel_bestFlagAndScreenFrame() throws Exception {
        // red when ScoreHandOver returns newBest false (attempt.finished and the list would say best false for the first run)
        Created session = newSession();
        Pupil pupil = join(session, "Pupil1");
        installReferenceModel(pupil);
        start(session);
        Feed screen = screenFeed(session);
        Feed queue = playerFeed(pupil);
        quiet(screen);

        UUID first = startAttempt(pupil);
        JsonNode firstFinished = queue.next("attempt.finished", WAIT * 1000);
        assertThat(firstFinished).as("attempt.finished of the first run").isNotNull();
        assertThat(firstFinished.path("data").path("attempt").path("id").asString()).isEqualTo(first.toString());
        assertThat(firstFinished.path("data").path("attempt").path("status").asString()).isEqualTo("SUCCESS");
        assertThat(firstFinished.path("data").path("attempt").path("best").asBoolean()).isTrue();
        await("the first run settled", () -> "SUCCESS".equals(attemptStatus(first)));

        assertThat(bestRows(pupil.id())).hasSize(1);
        assertThat(bestRows(pupil.id()).get(0).get("attempt_id")).isEqualTo(first);
        assertThat(bestRows(pupil.id()).get(0).get("combined_score").toString()).startsWith("100");
        long deadline = System.nanoTime() + 2_000_000_000L;
        JsonNode scored = null;
        while (scored == null && System.nanoTime() < deadline) {
            JsonNode frame = screen.next(500);
            if (frame != null && frame.path("data").path("overall").get(0).path("completedStages").asInt() == 1) {
                scored = frame.path("data").path("overall").get(0);
            }
        }
        assertThat(scored).as("a screen frame with the score within 2 s of the settle").isNotNull();
        assertThat(scored.path("overallScore").asDouble()).isEqualTo(100.0);
        assertThat(scored.path("stageScores").get(0).path("combined").asDouble()).isEqualTo(100.0);
        JsonNode listed = TREES.readTree(playerGet(pupil, PLAYER + "/attempts?stage=1").body()).path("items");
        assertThat(byParticipant(listed, first, "id").path("best").asBoolean()).isTrue();

        UUID second = startAttempt(pupil);
        JsonNode secondFinished = queue.next("attempt.finished", WAIT * 1000);
        assertThat(secondFinished).as("attempt.finished of the second run").isNotNull();
        assertThat(secondFinished.path("data").path("attempt").path("id").asString()).isEqualTo(second.toString());
        assertThat(secondFinished.path("data").path("attempt").path("best").asBoolean()).as("an identical run is not a new best").isFalse();
        await("the second run settled", () -> "SUCCESS".equals(attemptStatus(second)));
        JsonNode both = TREES.readTree(playerGet(pupil, PLAYER + "/attempts?stage=1").body()).path("items");
        assertThat(byParticipant(both, first, "id").path("best").asBoolean()).isTrue();
        assertThat(byParticipant(both, second, "id").path("best").asBoolean()).isFalse();
        assertThat(bestRows(pupil.id()).get(0).get("attempt_id")).as("the row still points at the first run").isEqualTo(first);
    }
}
