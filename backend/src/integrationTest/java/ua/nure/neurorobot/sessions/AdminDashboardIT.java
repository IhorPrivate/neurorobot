package ua.nure.neurorobot.sessions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Rows I13, I14 and I24: the teacher dashboard while the ports of the later features are stubs. */
class AdminDashboardIT extends SessionItSupport {

    private static String dashboardPath(UUID sessionId) {
        return SESSIONS + "/" + sessionId + "/dashboard";
    }

    private Json timer(UUID sessionId) throws Exception {
        return ok(adminGet(dashboardPath(sessionId))).get("timer");
    }

    // red when: the world is the summary (no observations or actions), the planned time is not the lesson budget, the
    // participant list or analytics are not empty, or the leaderboard is not the empty preliminary table of version 0
    @Test
    void I13_I09_dashboard_ofAFreshSession_worldViewTimerAndEmptyTables() throws Exception {
        Created session = newSession();

        Json dashboard = ok(adminGet(dashboardPath(session.id())));

        assertThat(dashboard.get("session").get("id").text()).isEqualTo(session.id().toString());
        assertThat(dashboard.get("joinUrl").text()).endsWith("/player/join?code=" + session.code());
        Json world = dashboard.get("world");
        assertThat(world.get("worldKey").text()).isEqualTo("robotics");
        assertThat(world.get("title").text()).isEqualTo("Robotics");
        assertThat(world.has("observations")).as("WorldViewDto, not WorldSummaryDto").isTrue();
        assertThat(world.get("observations").size()).isPositive();
        assertThat(world.get("actions").size()).isGreaterThanOrEqualTo(2);
        assertThat(dashboard.get("timer").get("plannedDurationMs").number()).isEqualTo(1_800_000L);
        assertThat(dashboard.get("timer").get("elapsedMs").number()).isZero();
        assertThat(dashboard.get("participants").size()).isZero();
        Json analytics = dashboard.get("analytics");
        for (String counter : new String[] {"participantCount", "onlineCount", "readyCount", "waitingCount", "stage1SuccessCount",
                "stage2SuccessCount", "attemptsTotal", "attemptsSuccessful", "collisionsTotal", "dangerousDecisionsTotal",
                "otherMistakesTotal", "trainingJobsCompleted"}) {
            assertThat(analytics.get(counter).number()).as(counter).isZero();
        }
        // I09, red when: stageSuccessCounts is not on the wire (@JsonIgnore) or a fresh session counts a success
        assertThat(analytics.get("stageSuccessCounts").items()).hasSizeBetween(2, 5)
                .allSatisfy(count -> assertThat(count.number()).isZero());
        for (String strategy : new String[] {"EXPLORER", "CAUTIOUS", "REWARD_SEEKER"}) {
            assertThat(analytics.get("strategyCounts").get(strategy).number()).as(strategy).isZero();
        }
        Json leaderboard = dashboard.get("leaderboard");
        assertThat(leaderboard.get("version").number()).isZero();
        assertThat(leaderboard.get("preliminary").bool()).isTrue();
        assertThat(leaderboard.get("final").bool()).isFalse();
        assertThat(leaderboard.get("overall").size()).isZero();
        assertThat(dashboard.get("serverTime").isNull()).isFalse();
    }

    // red when: the effective time ignores the running pause (it grows with the lesson clock), the pause total misses the
    // running pause, or the game clock stays frozen after the resume. The clock facts are moved into the past by SQL, so
    // that nothing waits; effective may differ by a millisecond because the two readings take the time one after the other
    @Test
    void I14_dashboard_whilePausedElapsedGrowsEffectiveStandsStill_afterResumeEffectiveGrowsAgain() throws Exception {
        Created session = newSession();
        run(session.id(), "start", 0);
        pause(session.id(), 1, null);
        backdate(session.id(), 2);

        Json first = timer(session.id());
        backdate(session.id(), 5);
        Json second = timer(session.id());

        assertThat(first.get("pauseTotalMs").number()).as("the running pause counts").isGreaterThanOrEqualTo(2_000L);
        assertThat(second.get("pauseTotalMs").number()).isGreaterThanOrEqualTo(first.get("pauseTotalMs").number() + 5_000L);
        assertThat(second.get("elapsedMs").number()).isGreaterThanOrEqualTo(first.get("elapsedMs").number() + 5_000L);
        assertThat(second.get("effectiveElapsedMs").number()).isCloseTo(first.get("effectiveElapsedMs").number(), within(100L));
        assertThat(second.get("remainingMs").number()).isLessThan(first.get("remainingMs").number());

        run(session.id(), "resume", 2);
        long afterResume = timer(session.id()).get("effectiveElapsedMs").number();
        await("the effective time to grow after the resume",
                () -> timer(session.id()).get("effectiveElapsedMs").number() > afterResume);
        assertThat(timer(session.id()).get("pauseTotalMs").number()).as("the finished pause").isGreaterThanOrEqualTo(7_000L);
    }

    // red when: the served document still types AdminDashboard.world as WorldSummaryDto
    @Test
    void I24_openApi_adminDashboardWorldIsWorldViewDto() throws Exception {
        Json document = json(get("/v3/api-docs").body());

        String world = String.valueOf(document.get("components").get("schemas").get("AdminDashboard").get("properties").get("world"));

        assertThat(world).contains("WorldViewDto").doesNotContain("WorldSummaryDto");
    }
}
