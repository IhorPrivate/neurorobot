package ua.nure.neurorobot.scores;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import tools.jackson.databind.JsonNode;
import ua.nure.neurorobot.scores.service.BestScoreUpdate;
import ua.nure.neurorobot.scores.service.SettledAttempt;

/** Rows I01 and I02: the best row of a stage in the real database, alone and under 22 settles at once. */
class BestScoreIT extends ScoresItSupport {

    private static void assertRow(Map<String, Object> row, int stage, UUID attemptId, int attemptNo, String quality, String speed,
            String combined, int ticks) {
        assertThat(row.get("stage_no")).isEqualTo(stage);
        assertThat(row.get("attempt_id")).isEqualTo(attemptId);
        assertThat(row.get("attempt_no")).isEqualTo(attemptNo);
        assertThat((BigDecimal) row.get("quality_score")).isEqualByComparingTo(quality);
        assertThat((BigDecimal) row.get("speed_score")).isEqualByComparingTo(speed);
        assertThat((BigDecimal) row.get("combined_score")).isEqualByComparingTo(combined);
        assertThat(row.get("simulated_ticks")).isEqualTo(ticks);
    }

    @Test
    @DisplayName("I01 settles of one pupil leave one row per stage pointing at the best attempt; the attempts rows stay as they were; a row pointing at an attempt of another stage is refused")
    void settles_oneRowPerStage_pointingAtTheBestAttempt() throws Exception {
        // red when a later equal attempt replaces the row (stage 1 would point at the third attempt)
        Created session = newSession();
        Pupil pupil = join(session, "Pupil1");

        Played first = win(pupil, 1, 1, "70.000", "60.000", "65.000", 20);
        Played second = win(pupil, 1, 2, "90.000", "80.000", "85.000", 15);
        Played equalLater = win(pupil, 1, 3, "90.000", "80.000", "85.000", 15);
        Played failure = lose(pupil, 2, 1);
        Played stageTwo = win(pupil, 2, 2, "60.000", "50.000", "55.000", 30);

        assertThat(first.update()).isEqualTo(new BestScoreUpdate(true, true, false));
        assertThat(second.update()).isEqualTo(new BestScoreUpdate(false, true, true));
        assertThat(equalLater.update()).isEqualTo(new BestScoreUpdate(false, false, false));
        assertThat(failure.update()).isEqualTo(new BestScoreUpdate(false, false, false));
        assertThat(stageTwo.update()).isEqualTo(new BestScoreUpdate(true, true, false));
        List<Map<String, Object>> rows = bestRows(pupil.id());
        assertThat(rows).hasSize(2);
        assertRow(rows.get(0), 1, second.attemptId(), 2, "90.000", "80.000", "85.000", 15);
        assertRow(rows.get(1), 2, stageTwo.attemptId(), 2, "60.000", "50.000", "55.000", 30);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM attempts WHERE participant_id = ?", Integer.class, pupil.id()))
                .isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM attempts WHERE participant_id = ? AND (status <> 'ABORTED' "
                + "OR quality_score IS NOT NULL OR speed_score IS NOT NULL OR combined_score IS NOT NULL OR simulated_ticks IS NOT NULL)",
                Integer.class, pupil.id())).as("scores never writes to attempts").isZero();

        UUID otherStage = insertAttempt(pupil, 2, 3);
        assertThatThrownBy(() -> jdbc.update("UPDATE best_stage_scores SET attempt_id = ? WHERE participant_id = ? AND stage_no = 1",
                otherStage, pupil.id())).isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_best_attempt_same_owner_stage");
    }

    private <T> List<T> inParallel(List<Callable<T>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch gate = new CountDownLatch(1);
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    gate.await();
                    return task.call();
                }));
            }
            gate.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get(WAIT, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @DisplayName("I02 20 pupils settle in parallel and two settles of one pupil race: no failure, every row right, the version grows only by flushes, one frame within 2 s holds all 20 rows")
    void settles_inParallel_noDeadlock_versionGrowsByFlushesOnly() throws Exception {
        // red when updateBest increments the leaderboard version itself (it would grow by 22, not by the number of frames)
        Created session = newSession();
        List<Pupil> pupils = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            pupils.add(join(session, String.format("Pupil%02d", i)));
        }
        start(session);
        unlock(session.id(), versionInDb(session.id()));
        Feed screen = screenFeed(session);
        quiet(screen);
        long before = leaderboardVersionInDb(session.id());

        List<SettledAttempt> attempts = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            attempts.add(winning(pupils.get(i), 1, 1, "80.000", "70.000", String.format("%d.000", 50 + i), 10 + i));
        }
        SettledAttempt racingWeak = winning(pupils.get(0), 2, 1, "50.000", "50.000", "60.000", 30);
        SettledAttempt racingStrong = winning(pupils.get(0), 2, 2, "70.000", "70.000", "75.000", 25);
        List<Callable<BestScoreUpdate>> tasks = new ArrayList<>();
        for (SettledAttempt attempt : attempts) {
            tasks.add(() -> settle(attempt));
        }
        tasks.add(() -> settle(racingWeak));
        tasks.add(() -> settle(racingStrong));

        List<BestScoreUpdate> updates = inParallel(tasks);

        assertThat(updates).hasSize(22);
        for (int i = 0; i < 20; i++) {
            assertRow(bestRows(pupils.get(i).id()).get(0), 1, attempts.get(i).attemptId(), 1, "80.000", "70.000",
                    String.format("%d.000", 50 + i), 10 + i);
        }
        List<Map<String, Object>> racing = bestRows(pupils.get(0).id());
        assertThat(racing).hasSize(2);
        assertRow(racing.get(1), 2, racingStrong.attemptId(), 2, "70.000", "70.000", "75.000", 25);

        JsonNode firstFrame = screen.next(2000);
        assertThat(firstFrame).as("a frame within 2 s of the settles; version in the database moved by "
                + (leaderboardVersionInDb(session.id()) - before)).isNotNull();
        assertThat(firstFrame.path("data").path("overall").size()).isEqualTo(20);
        List<JsonNode> frames = new ArrayList<>();
        frames.add(firstFrame);
        frames.addAll(screen.collect(900));
        JsonNode last = frames.get(frames.size() - 1).path("data");
        for (JsonNode row : last.path("overall")) {
            assertThat(row.path("completedStages").asInt()).as(row.path("alias").asString()).isGreaterThanOrEqualTo(1);
        }
        assertThat(leaderboardVersionInDb(session.id()) - before).as("one version per published frame").isEqualTo(frames.size());
        assertThat(last.path("version").asLong()).isEqualTo(leaderboardVersionInDb(session.id()));
    }
}
