package ua.nure.neurorobot.participants;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;
import ua.nure.neurorobot.events.api.SessionStarted;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.support.SessionFixture;

/** Rows I08, I09, I10 and I15: the command pipeline over HTTP, the session listeners and the once-per-transaction version. */
class PlayerCommandPipelineIT extends AbstractParticipantsIT {

    private static final String READY = "/api/v1/player/ready";
    private static final String COMPLETE = "/api/v1/player/stage/complete";

    private int receipts(UUID participantId) {
        Integer count = jdbc.queryForObject("SELECT count(*) FROM command_receipts WHERE participant_id = ?", Integer.class,
                participantId);
        return count;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> participantOf(HttpResponse<String> response) {
        return (Map<String, Object>) map(response.body()).get("participant");
    }

    @Test
    @DisplayName("I08 ready moves the version 0 to 1; a repeat answers the stored body with Idempotent-Replay; another body is COMMAND_ID_REUSED; a stale version is STATE_VERSION_CONFLICT; one receipt")
    void i08_readyThroughThePipeline() throws Exception {
        // red when the receipt is not stored: the repeat runs the command again and the version grows to 2
        SessionFixture session = newSession();
        Joined joined = join(session, "Robo");
        UUID commandId = UUID.randomUUID();

        HttpResponse<String> first = post(READY, readyBody(commandId, 0, true), joined.token());

        assertThat(first.statusCode()).as(first.body()).isEqualTo(200);
        assertThat(first.headers().firstValue("Idempotent-Replay")).isEmpty();
        assertThat(map(first.body()).get("stateVersion")).isEqualTo(1);
        assertThat(participantOf(first).get("status")).isEqualTo("READY");
        assertThat(participantOf(first).get("participantId")).isEqualTo(joined.participantId().toString());
        assertThat((List<?>) map(first.body()).get("stages")).hasSize(2);
        assertThat(stateVersion(joined.participantId())).isEqualTo(1L);
        assertThat(status(joined.participantId())).isEqualTo("READY");

        HttpResponse<String> repeat = post(READY, readyBody(commandId, 0, true), joined.token());

        assertThat(repeat.statusCode()).as(repeat.body()).isEqualTo(200);
        assertThat(repeat.headers().firstValue("Idempotent-Replay")).contains("true");
        assertThat(map(repeat.body()).get("stateVersion")).isEqualTo(1);
        assertThat(participantOf(repeat).get("status")).isEqualTo("READY");
        assertThat(participantOf(repeat).get("participantId")).isEqualTo(joined.participantId().toString());
        assertThat((List<?>) map(repeat.body()).get("stages")).hasSize(2);
        assertThat(stateVersion(joined.participantId())).isEqualTo(1L);

        HttpResponse<String> reused = post(READY, readyBody(commandId, 0, false), joined.token());

        assertThat(reused.statusCode()).as(reused.body()).isEqualTo(409);
        assertThat(problemCode(reused)).isEqualTo("COMMAND_ID_REUSED");

        HttpResponse<String> stale = post(READY, readyBody(UUID.randomUUID(), 0, false), joined.token());

        assertThat(stale.statusCode()).as(stale.body()).isEqualTo(409);
        assertThat(problemCode(stale)).isEqualTo("STATE_VERSION_CONFLICT");
        assertThat(map(stale.body()).get("currentStateVersion")).isEqualTo(1);
        assertThat(stateVersion(joined.participantId())).isEqualTo(1L);
        assertThat(status(joined.participantId())).isEqualTo("READY");
        assertThat(receipts(joined.participantId())).isEqualTo(1);
    }

    @Test
    @DisplayName("I09 ready while the session is ACTIVE answers 409 SESSION_NOT_IN_LOBBY, the version stays and no receipt remains")
    void i09_readyOutsideTheLobby() throws Exception {
        // red when the LOBBY check is removed: the command succeeds and the version grows
        SessionFixture session = newSession();
        Joined joined = join(session, "Robo");
        stubSession(session, SessionStatus.ACTIVE, 1, false, 3L);

        HttpResponse<String> response = post(READY, readyBody(UUID.randomUUID(), 0, true), joined.token());

        assertThat(response.statusCode()).as(response.body()).isEqualTo(409);
        assertThat(problemCode(response)).isEqualTo("SESSION_NOT_IN_LOBBY");
        assertThat(stateVersion(joined.participantId())).isEqualTo(0L);
        assertThat(status(joined.participantId())).isEqualTo("JOINED");
        assertThat(receipts(joined.participantId())).isEqualTo(0);
    }

    @Test
    @DisplayName("I10 a committed SessionStarted opens stage 1 (PLAYING, version 1); completing stage 1 answers 200: stage and participant WAITING, version 2")
    void i10_sessionStartedThenCompleteStage() throws Exception {
        // red when the listener method has no @EventListener: stage 1 stays LOCKED and the participant JOINED
        SessionFixture session = newSession();
        Joined joined = join(session, "Robo");
        stubSession(session, SessionStatus.ACTIVE, 1, false, 2L);

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> eventPublisher.publishEvent(
                new SessionStarted(session.sessionId(), session.adminId(), 2L, Instant.now())));

        assertThat(jdbc.queryForList("SELECT status FROM stage_progress WHERE participant_id = ? ORDER BY stage_no", String.class,
                joined.participantId())).containsExactly("OPEN", "LOCKED");
        assertThat(status(joined.participantId())).isEqualTo("PLAYING");
        assertThat(stateVersion(joined.participantId())).isEqualTo(1L);
        assertThat(jdbc.queryForObject("SELECT current_stage FROM participant_state WHERE participant_id = ?", Integer.class,
                joined.participantId())).isEqualTo(1);

        HttpResponse<String> complete = post(COMPLETE, completeBody(UUID.randomUUID(), 1, 1), joined.token());

        assertThat(complete.statusCode()).as(complete.body()).isEqualTo(200);
        assertThat(map(complete.body()).get("stateVersion")).isEqualTo(2);
        assertThat(participantOf(complete).get("status")).isEqualTo("WAITING");
        assertThat(jdbc.queryForList("SELECT status FROM stage_progress WHERE participant_id = ? ORDER BY stage_no", String.class,
                joined.participantId())).containsExactly("WAITING", "LOCKED");
        assertThat(status(joined.participantId())).isEqualTo("WAITING");
        assertThat(stateVersion(joined.participantId())).isEqualTo(2L);
    }

    @Test
    @DisplayName("I08 stage completion with stage 6 is 400 VALIDATION_FAILED and leaves no receipt")
    void i08_completeStageAboveTheBound() throws Exception {
        // red when StageCompleteRequest.stage allows 6: the service answers instead of the validation
        SessionFixture session = newSession();
        Joined joined = join(session, "Robo");

        HttpResponse<String> response = post(COMPLETE, completeBody(UUID.randomUUID(), 0, 6), joined.token());

        assertThat(response.statusCode()).as(response.body()).isEqualTo(400);
        assertThat(problemCode(response)).isEqualTo("VALIDATION_FAILED");
        assertThat(receipts(joined.participantId())).isEqualTo(0);
    }

    @Test
    @DisplayName("I15 two mutate calls for one participant in one transaction add one to the state version")
    void i15_mutateTwiceInOneTransaction_addsOne() throws Exception {
        // red when the version is bumped on every call: the version grows by 2
        SessionFixture session = newSession();
        Joined joined = join(session, "Robo");
        long before = stateVersion(joined.participantId());

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            stateService.mutate(joined.participantId(), context -> null);
            stateService.mutate(joined.participantId(), context -> null);
        });

        assertThat(stateVersion(joined.participantId())).isEqualTo(before + 1);
    }
}
