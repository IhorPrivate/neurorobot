package ua.nure.neurorobot.scores;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** Rows I07 and I08: who may read the leaderboard, and what a fresh and a published table carry. */
class LeaderboardAccessIT extends ScoresItSupport {

    @Test
    @DisplayName("I07 the screen of the session and its teacher read the table; the screen of another session, another teacher and a pupil are refused; no cookie is 401")
    void getLeaderboard_permissions() throws Exception {
        // red when requireViewer is removed (the screen of another session would read this table)
        Created session = newSession();
        Admin other = newAdmin();
        Created foreign = newSession(other);
        Pupil pupil = join(session, "Pupil1");
        String path = leaderboardPath(session.id());

        HttpResponse<String> own = screenGet(path, session.screenToken());
        assertThat(own.statusCode()).as(own.body()).isEqualTo(200);
        assertThat(TREES.readTree(own.body()).path("sessionId").asString()).isEqualTo(session.id().toString());

        problem(screenGet(path, foreign.screenToken()), 403, "FORBIDDEN");

        HttpResponse<String> owner = adminGet(path);
        assertThat(owner.statusCode()).as(owner.body()).isEqualTo(200);
        problem(adminGet(other, path), 403, "FORBIDDEN");

        HttpResponse<String> asPupil = playerGet(pupil, path);
        assertThat(asPupil.statusCode()).as(asPupil.body()).isIn(401, 403);

        problem(get(path), 401, "UNAUTHENTICATED");
    }

    @Test
    @DisplayName("I08 a fresh session answers version 0 and empty tables; after a publication GET carries the published version and the stage; two GETs leave the version alone")
    void getLeaderboard_freshThenPublished_readsDoNotIncrement() throws Exception {
        // red when GET increments the version (the two reads would differ and the stored counter would move)
        Created session = newSession();

        JsonNode fresh = TREES.readTree(leaderboardAsScreen(session).body());
        assertThat(fresh.path("version").asLong()).isZero();
        assertThat(fresh.path("overall").size()).isZero();
        assertThat(fresh.path("quality").size()).isZero();
        assertThat(fresh.path("speed").size()).isZero();
        assertThat(fresh.path("preliminary").asBoolean()).isTrue();
        assertThat(fresh.path("final").asBoolean()).isFalse();

        Feed screen = screenFeed(session);
        Pupil pupil = join(session, "Pupil1");
        start(session);
        win(pupil, 1, 1, "80.000", "70.000", "75.000", 12);
        quiet(screen);
        long published = leaderboardVersionInDb(session.id());
        assertThat(published).as("at least one publication").isPositive();

        JsonNode one = TREES.readTree(leaderboardAsScreen(session).body());
        JsonNode two = TREES.readTree(leaderboardAsScreen(session).body());

        assertThat(one.path("version").asLong()).isEqualTo(published);
        assertThat(one.path("stage").asInt()).isEqualTo(1);
        assertThat(one.path("final").asBoolean()).isFalse();
        assertThat(one.path("overall").get(0).path("completedStages").asInt()).isEqualTo(1);
        assertThat(two.path("version").asLong()).isEqualTo(published);
        assertThat(leaderboardVersionInDb(session.id())).isEqualTo(published);
    }
}
