package ua.nure.neurorobot.sessions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import ua.nure.neurorobot.worlds.dto.WorldLevelSummaryDto;
import ua.nure.neurorobot.worlds.dto.WorldSummaryDto;
import ua.nure.neurorobot.worlds.sdk.WorldType;
import ua.nure.neurorobot.worlds.service.WorldConfigService;

/** Rows A17 to A19: a session over more than two levels, the world faked by a spy on the level summary. */
class SessionLevelsIT extends SessionItSupport {

    @MockitoSpyBean
    private WorldConfigService worldConfig;

    private static WorldSummaryDto summary(int count) {
        return new WorldSummaryDto("robotics", "fake", "Robotics", "d", WorldType.GRID_NAVIGATION,
                IntStream.rangeClosed(1, count).mapToObj(i -> new WorldLevelSummaryDto(i, "Level " + i)).toList());
    }

    private String unlockPath(UUID id) {
        return SESSIONS + "/" + id + "/unlock";
    }

    private HttpResponse<String> unlockStage(UUID id, int stage) throws Exception {
        return adminPost(unlockPath(id), unlockBody(UUID.randomUUID(), versionInDb(id), stage));
    }

    private int stageInDb(UUID id) {
        return jdbc.queryForObject("SELECT current_stage FROM game_sessions WHERE id = ?", Integer.class, id);
    }

    private Json finalLeaderboard(UUID id) {
        return json(jdbc.queryForObject("SELECT CAST(final_leaderboard AS text) FROM game_sessions WHERE id = ?",
                String.class, id));
    }

    // red when: UNLOCK stores the constant 2
    @Test
    void A17_fiveLevels_unlockToFiveThenFinish_stagesVersionsAndJournal() throws Exception {
        doReturn(summary(5)).when(worldConfig).worldSummary(anyString(), anyString());
        UUID id = newSession().id();
        run(id, "start", 0);

        for (int stage = 2; stage <= 5; stage++) {
            long before = versionInDb(id);
            Json unlocked = ok(unlockStage(id, stage));
            assertThat(unlocked.get("status").text()).isEqualTo("ACTIVE");
            assertThat(unlocked.get("stage").number()).isEqualTo(stage);
            assertThat(unlocked.get("version").number()).isEqualTo(before + 1);
        }
        assertThat(stageInDb(id)).isEqualTo(5);
        problem(unlockStage(id, 5), 409, "ILLEGAL_TRANSITION");

        Json finished = run(id, "finish", versionInDb(id));

        assertThat(finished.get("status").text()).isEqualTo("FINISHED");
        assertThat(finished.get("stage").number()).isEqualTo(6);
        assertThat(finalLeaderboard(id).get("stage").number()).isEqualTo(6);
        List<String> types = journalTypes(id).stream()
                .filter(t -> t.startsWith("stage") || t.equals("session_finished")).toList();
        assertThat(types).containsExactly("stage1_completed", "stage2_completed", "stage3_completed", "stage4_completed",
                "session_finished");
    }

    // red when: the condition "requested stage > levels of the world" is removed
    @Test
    void A18_threeLevels_unlockPastTheLastIsRefused_andAnEarlierUnlockReplays() throws Exception {
        doReturn(summary(3)).when(worldConfig).worldSummary(anyString(), anyString());
        UUID id = newSession().id();
        run(id, "start", 0);
        ok(unlockStage(id, 2));
        String body = unlockBody(UUID.randomUUID(), versionInDb(id), 3);
        HttpResponse<String> first = adminPost(unlockPath(id), body);
        ok(first);
        long version = versionInDb(id);
        List<String> rows = controlTypes(id);

        problem(unlockStage(id, 4), 409, "ILLEGAL_TRANSITION");

        assertThat(versionInDb(id)).isEqualTo(version);
        assertThat(stageInDb(id)).isEqualTo(3);
        assertThat(controlTypes(id)).isEqualTo(rows);
        HttpResponse<String> replay = adminPost(unlockPath(id), body);
        assertThat(replay.statusCode()).as(replay.body()).isEqualTo(200);
        assertThat(replay.headers().firstValue("Idempotent-Replay")).contains("true");
        assertThat(json(replay.body()).raw()).isEqualTo(json(first.body()).raw());
        assertThat(run(id, "finish", version).get("stage").number()).isEqualTo(4);
    }

    // red when: FINISH stores the constant 3
    @Test
    void A19_realWorld_finishDuringLevelOneFromAPause_andCancelKeepsTheStage() throws Exception {
        UUID id = newSession().id();
        run(id, "start", 0);
        pause(id, 1, "Look at the screen");

        Json finished = run(id, "finish", 2);

        assertThat(finished.get("status").text()).isEqualTo("FINISHED");
        assertThat(finished.get("stage").number()).isEqualTo(2);
        assertThat(finished.get("paused").bool()).isFalse();
        assertThat(finalLeaderboard(id).get("stage").number()).isEqualTo(2);

        UUID second = newSession().id();
        run(second, "start", 0);
        Json cancelled = run(second, "cancel", 1);
        assertThat(cancelled.get("status").text()).isEqualTo("CANCELLED");
        assertThat(cancelled.get("stage").number()).isEqualTo(1);
    }
}
