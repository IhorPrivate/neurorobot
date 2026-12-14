package ua.nure.neurorobot.attempts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import tools.jackson.databind.JsonNode;
import ua.nure.neurorobot.simulation.ReferenceModels;

/** Rows T37-T39 and T44: whole runs at the real pace against the real world, model engine, wallet and database. */
class AttemptFlowIT extends AttemptItSupport {

    @Test
    @DisplayName("T37 REF on level 1: 201 RUNNING, then SUCCESS by GOAL with 9 steps, 100/100/100, 60 coins, balance 160, active cleared, version +1, journal")
    void run_refModelLevel1_succeedsAndSettlesEverything() throws Exception {
        // red when setActiveAttempt(null) is skipped (the pupil would stay busy after the run)
        Lesson lesson = newLesson();
        Player pupil = join(lesson, "Pupil1", ReferenceModels.ref());
        startSession(lesson);
        long before = participantVersion(pupil.id());
        assertThat(balance(pupil.id())).isEqualTo(100);

        HttpResponse<String> started = startRaw(pupil, UUID.randomUUID(), before);

        assertThat(started.statusCode()).as(started.body()).isEqualTo(201);
        JsonNode body = tree(started);
        UUID attemptId = UUID.fromString(body.path("attempt").path("id").asString());
        assertThat(body.path("attempt").path("status").asString()).isEqualTo("RUNNING");
        assertThat(body.path("attempt").path("attemptNo").asInt()).isEqualTo(1);
        assertThat(body.path("stateVersion").asLong()).isEqualTo(before + 1);
        assertThat(body.path("tickIntervalMs").asInt()).isEqualTo(400);
        assertThat(body.path("initialState").path("tick").asInt()).isZero();
        assertThat(attemptsUsed(pupil.id(), 1)).isEqualTo(1);
        assertThat(activeAttemptId(pupil.id())).isEqualTo(attemptId);

        awaitStatus(attemptId, "SUCCESS");

        Map<String, Object> row = attemptRow(attemptId);
        assertThat(row.get("end_reason")).isEqualTo("GOAL");
        assertThat(row.get("steps")).isEqualTo(9);
        assertThat(row.get("simulated_ticks")).isEqualTo(9);
        assertNumber(row.get("quality_score"), "100");
        assertNumber(row.get("speed_score"), "100");
        assertNumber(row.get("combined_score"), "100");
        assertThat(row.get("coins_earned")).isEqualTo(60);
        assertThat(row.get("mistakes")).isEqualTo(0);
        assertThat(row.get("finished_at")).isNotNull();
        assertThat(storedSteps(attemptId)).extracting(step -> step.get("step_no")).containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9);
        assertThat(balance(pupil.id())).isEqualTo(160);
        assertThat(activeAttemptId(pupil.id())).isNull();
        assertThat(participantVersion(pupil.id())).isEqualTo(before + 2);
        assertThat(journalTypes(pupil.id())).contains("attempt_started", "attempt_finished");
        assertThat(attemptsUsed(pupil.id(), 1)).isEqualTo(1);
    }

    @Test
    @DisplayName("T38 FWD on level 1 twice: FAILURE by LOOP with combined 0; participation coins 20 once, then 0; journal attempt_failed")
    void run_fwdModelTwice_failsByLoopAndPaysParticipationOnce() throws Exception {
        // red when participation is paid for every attempt (the second coins_earned would be 20)
        Lesson lesson = newLesson();
        Player pupil = join(lesson, "Pupil1", ReferenceModels.fwd());
        startSession(lesson);

        UUID first = startAttempt(pupil);
        awaitStatus(first, "FAILURE");
        UUID second = startAttempt(pupil);
        awaitStatus(second, "FAILURE");

        Map<String, Object> one = attemptRow(first);
        Map<String, Object> two = attemptRow(second);
        for (Map<String, Object> row : List.of(one, two)) {
            assertThat(row.get("end_reason")).isEqualTo("LOOP");
            assertThat(row.get("steps")).isEqualTo(6);
            assertThat(row.get("simulated_ticks")).isEqualTo(6);
            assertNumber(row.get("combined_score"), "0");
            assertThat(row.get("quality_score")).isNull();
            assertThat(row.get("speed_score")).isNull();
            assertThat(row.get("collisions")).isEqualTo(1);
        }
        assertThat(one.get("attempt_no")).isEqualTo(1);
        assertThat(two.get("attempt_no")).isEqualTo(2);
        assertThat(one.get("coins_earned")).isEqualTo(20);
        assertThat(two.get("coins_earned")).isEqualTo(0);
        assertThat(balance(pupil.id())).isEqualTo(120);
        assertThat(journalTypes(pupil.id()).stream().filter("attempt_failed"::equals).count()).isEqualTo(2L);
        assertThat(attemptsUsed(pupil.id(), 1)).isEqualTo(2);
    }

    @Test
    @DisplayName("T39 three settled attempts make the stage and the pupil WAITING; the fourth start is refused (409 STAGE_NOT_OPEN) and no fourth row exists")
    void run_threeSettledAttempts_closeTheStageForTheFourthStart() throws Exception {
        // row adjusted: once the stage is WAITING the guard answers STAGE_NOT_OPEN before ATTEMPT_LIMIT_REACHED; the limit
        // problem itself is reached through the database backstop (T43). Red when markStageWaiting is skipped.
        Lesson lesson = newLesson();
        Player pupil = join(lesson, "Pupil1", ReferenceModels.fwd());
        startSession(lesson);

        for (int i = 1; i <= 3; i++) {
            UUID attempt = startAttempt(pupil);
            awaitStatus(attempt, "FAILURE");
        }

        assertThat(jdbc.queryForObject("SELECT status FROM stage_progress WHERE participant_id = ? AND stage_no = 1", String.class,
                pupil.id())).isEqualTo("WAITING");
        assertThat(jdbc.queryForObject("SELECT status FROM participants WHERE id = ?", String.class, pupil.id())).isEqualTo("WAITING");
        assertThat(attemptsUsed(pupil.id(), 1)).isEqualTo(3);
        HttpResponse<String> fourth = startRaw(pupil, UUID.randomUUID(), participantVersion(pupil.id()));
        assertProblem(fourth, 409, "STAGE_NOT_OPEN");
        assertThat(attemptRows(pupil.id())).isEqualTo(3);
        assertThat(attemptsUsed(pupil.id(), 1)).isEqualTo(3);
    }

    @Test
    @DisplayName("T44 after a run the version of the attempt row equals its steps (one UPDATE per tick and one settlement); the trigger refuses an UPDATE of the settled row and of a step")
    void run_afterSettlement_hasOneUpdatePerTickAndImmutableRows() throws Exception {
        // red when the settlement flushes status and coins in two flushes (state_version would be steps + 1)
        Lesson lesson = newLesson();
        Player pupil = join(lesson, "Pupil1", ReferenceModels.ref());
        startSession(lesson);

        UUID attemptId = startAttempt(pupil);
        awaitStatus(attemptId, "SUCCESS");

        Map<String, Object> row = attemptRow(attemptId);
        assertThat(row.get("steps")).isEqualTo(9);
        assertThat(row.get("state_version")).isEqualTo(9);
        assertThat(stepCount(attemptId)).isEqualTo(9);
        assertThatThrownBy(() -> jdbc.update("UPDATE attempts SET coins_earned = 99 WHERE id = ?", attemptId))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("is settled");
        assertThatThrownBy(() -> jdbc.update("UPDATE attempt_steps SET action = 'MOVE_LEFT' WHERE attempt_id = ? AND step_no = 1",
                attemptId)).isInstanceOf(DataAccessException.class).hasMessageContaining("append-only");
        assertThat(attemptRow(attemptId).get("coins_earned")).isEqualTo(60);
        assertThat(new BigDecimal(String.valueOf(attemptRow(attemptId).get("combined_score")))).isEqualByComparingTo("100");
    }
}
