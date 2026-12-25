package ua.nure.neurorobot.attempts;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import ua.nure.neurorobot.simulation.ReferenceModels;

/** Rows T53-T55: reading attempts (pupil and teacher), the decision trace of a recorded step, the dashboard counters. */
class AttemptReadIT extends AttemptItSupport {

    private String inspector(Lesson lesson, UUID participantId) {
        return SESSIONS + "/" + lesson.id() + "/participants/" + participantId + "/attempts";
    }

    @Test
    @DisplayName("T53 reading: list by stage, 400 for stage 6, a foreign replay is 404, no cookie 401; the teacher's list and replay for the owner, 403 for another admin, 404 for a pupil of another session")
    void read_listReplayAndInspector_respectTheOwnership() throws Exception {
        // red when the replay or the inspector skips the ownership check (a foreign id would answer 200)
        Lesson lesson = newLesson();
        Player pupil = join(lesson, "Pupil1", ReferenceModels.ref());
        Player other = join(lesson, "Pupil2", ReferenceModels.ref());
        startSession(lesson);
        UUID attemptId = startAttempt(pupil);
        awaitStatus(attemptId, "SUCCESS");

        HttpResponse<String> stage1 = playerGet(pupil, PLAYER + "/attempts?stage=1");
        assertThat(stage1.statusCode()).as(stage1.body()).isEqualTo(200);
        JsonNode items = tree(stage1).path("items");
        assertThat(items.size()).isEqualTo(1);
        assertThat(items.get(0).path("id").asString()).isEqualTo(attemptId.toString());
        assertThat(items.get(0).path("status").asString()).isEqualTo("SUCCESS");
        assertThat(tree(playerGet(pupil, PLAYER + "/attempts?stage=2")).path("items").size()).isZero();
        assertThat(tree(playerGet(pupil, PLAYER + "/attempts")).path("items").size()).isEqualTo(1);
        assertThat(tree(playerGet(other, PLAYER + "/attempts")).path("items").size()).isZero();
        assertThat(playerGet(pupil, PLAYER + "/attempts?stage=6").statusCode()).isEqualTo(400);

        HttpResponse<String> own = playerGet(pupil, PLAYER + "/attempts/" + attemptId + "/replay");
        assertThat(own.statusCode()).as(own.body()).isEqualTo(200);
        assertThat(tree(own).path("steps").size()).isEqualTo(9);
        assertProblem(playerGet(other, PLAYER + "/attempts/" + attemptId + "/replay"), 404, "ATTEMPT_NOT_FOUND");
        HttpResponse<String> anonymous = http.send(
                HttpRequest.newBuilder(uri(PLAYER + "/attempts")).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(anonymous.statusCode()).isEqualTo(401);

        HttpResponse<String> teacherList = adminGet(lesson.admin(), inspector(lesson, pupil.id()));
        assertThat(teacherList.statusCode()).as(teacherList.body()).isEqualTo(200);
        assertThat(tree(teacherList).path("items").size()).isEqualTo(1);
        HttpResponse<String> teacherReplay = adminGet(lesson.admin(), inspector(lesson, pupil.id()) + "/" + attemptId + "/replay");
        assertThat(teacherReplay.statusCode()).as(teacherReplay.body()).isEqualTo(200);
        assertThat(tree(teacherReplay).path("steps").size()).isEqualTo(9);

        Admin stranger = newAdmin();
        assertProblem(adminGet(stranger, inspector(lesson, pupil.id())), 403, "FORBIDDEN");
        assertProblem(adminGet(stranger, inspector(lesson, pupil.id()) + "/" + attemptId + "/replay"), 403, "FORBIDDEN");
        Lesson elsewhere = newLesson();
        Player foreign = join(elsewhere, "Pupil3");
        assertProblem(adminGet(lesson.admin(), inspector(lesson, foreign.id())), 404, "PARTICIPANT_NOT_FOUND");
        HttpResponse<String> noCookie = http.send(
                HttpRequest.newBuilder(uri(inspector(lesson, pupil.id()))).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(noCookie.statusCode()).isEqualTo(401);
    }

    @Test
    @DisplayName("I08 the stage query is 1 to 5: 6 and 0 are 400 and 5 is an empty list, for the pupil and the inspector")
    void I08_stageQueryBounds() throws Exception {
        // red when listAttempts or the inspector keeps @Max(2L) on stage (5 would be 400)
        Lesson lesson = newLesson();
        Player pupil = join(lesson, "Pupil1", ReferenceModels.ref());

        assertThat(playerGet(pupil, PLAYER + "/attempts?stage=6").statusCode()).isEqualTo(400);
        assertThat(playerGet(pupil, PLAYER + "/attempts?stage=0").statusCode()).isEqualTo(400);
        HttpResponse<String> own = playerGet(pupil, PLAYER + "/attempts?stage=5");
        assertThat(own.statusCode()).as(own.body()).isEqualTo(200);
        assertThat(tree(own).path("items").size()).isZero();

        assertThat(adminGet(lesson.admin(), inspector(lesson, pupil.id()) + "?stage=6").statusCode()).isEqualTo(400);
        HttpResponse<String> teacher = adminGet(lesson.admin(), inspector(lesson, pupil.id()) + "?stage=5");
        assertThat(teacher.statusCode()).as(teacher.body()).isEqualTo(200);
        assertThat(tree(teacher).path("items").size()).isZero();
    }

    @Test
    @DisplayName("T54 the decision trace of a recorded step of a model with a sensor outside the base keys: scores equal the stored Q-values; a foreign pupil gets 404")
    void trace_ofARecordedStep_replaysTheStoredObservation() throws Exception {
        // red when the trace is built from the model's feature list instead of the stored observation (the length would not fit)
        Lesson lesson = newLesson();
        Player pupil = join(lesson, "Pupil1", ReferenceModels.refWithBonusSensor());
        Player other = join(lesson, "Pupil2", ReferenceModels.ref());
        startSession(lesson);
        UUID attemptId = startAttempt(pupil);
        awaitStatus(attemptId, "SUCCESS");
        Map<String, Object> stored = storedSteps(attemptId).get(2);

        HttpResponse<String> response = playerGet(pupil, PLAYER + "/model/trace?attemptId=" + attemptId + "&stepNo=3");

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        JsonNode trace = tree(response);
        assertThat(trace.path("source").path("attemptId").asString()).isEqualTo(attemptId.toString());
        assertThat(trace.path("source").path("stepNo").asInt()).isEqualTo(3);
        double[] q = doubles(JSON.readTree((String) stored.get("q_values")));
        JsonNode scores = trace.path("actionScores");
        assertThat(scores.size()).isEqualTo(q.length);
        for (int i = 0; i < q.length; i++) {
            assertThat(scores.get(i).path("value").asDouble()).as("score " + i).isEqualTo(q[i]);
        }
        assertThat(trace.path("chosenAction").asString()).isEqualTo(stored.get("action"));
        assertThat(trace.path("observationKeys").size()).isEqualTo(5);
        assertThat(trace.path("observation").size()).isEqualTo(5);
        assertProblem(playerGet(other, PLAYER + "/model/trace?attemptId=" + attemptId + "&stepNo=3"), 404, "ATTEMPT_NOT_FOUND");
    }

    @Test
    @DisplayName("T55 the teacher's dashboard counts attempts: 3 in total, 1 successful, 1 collision, no dangerous decision, no other mistake")
    void dashboard_afterThreeAttempts_showsTheCounters() throws Exception {
        // red when the counters read a wrong status set or column (the numbers would differ)
        Lesson lesson = newLesson();
        Player good = join(lesson, "Pupil1", ReferenceModels.ref());
        Player bad = join(lesson, "Pupil2", ReferenceModels.fwd());
        Player cut = join(lesson, "Pupil3", ReferenceModels.ref());
        startSession(lesson);
        UUID goodId = startAttempt(good);
        UUID badId = startAttempt(bad);
        awaitStatus(goodId, "SUCCESS");
        awaitStatus(badId, "FAILURE");
        UUID cutId = startAttempt(cut);
        awaitSteps(cutId, 1);
        unlockStageTwo(lesson);
        awaitStatus(cutId, "ABORTED");

        HttpResponse<String> response = adminGet(lesson.admin(), SESSIONS + "/" + lesson.id() + "/dashboard");

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        JsonNode analytics = tree(response).path("analytics");
        assertThat(analytics.path("attemptsTotal").asInt()).as(analytics.toString()).isEqualTo(3);
        assertThat(analytics.path("attemptsSuccessful").asInt()).isEqualTo(1);
        assertThat(analytics.path("collisionsTotal").asInt()).isEqualTo(1);
        assertThat(analytics.path("dangerousDecisionsTotal").asInt()).isZero();
        assertThat(analytics.path("otherMistakesTotal").asInt()).isZero();
        List<BigDecimal> scores = jdbc.queryForList("SELECT combined_score FROM attempts WHERE id = ?", BigDecimal.class, badId);
        assertThat(scores).hasSize(1);
        assertThat(scores.get(0)).isEqualByComparingTo("0");
    }
}
