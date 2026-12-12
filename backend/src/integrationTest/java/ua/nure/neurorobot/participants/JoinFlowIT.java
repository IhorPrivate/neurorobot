package ua.nure.neurorobot.participants;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import ua.nure.neurorobot.support.SessionFixture;

/** Rows I01, I02, I03 and I05: join, alias rules, replay and sanitising over HTTP and PostgreSQL. */
class JoinFlowIT extends AbstractParticipantsIT {

    @Test
    @DisplayName("I01 join answers 201 with the cookie, a XXXX-XXXX recovery code and the rows; the cookie passes the auth filter on a heartbeat")
    void i01_join_createsTheRowsAndTheCookie() throws Exception {
        // red when the participant authenticator reads another cookie (nr_admin): the heartbeat answers 401
        SessionFixture session = newSession();

        HttpResponse<String> response = post("/api/v1/join", joinBody(UUID.randomUUID(), session.sessionCode(), "Robo", "Bolt"), null);

        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        String cookie = String.join("; ", response.headers().allValues("Set-Cookie"));
        assertThat(cookie).contains("nr_player=", "HttpOnly", "SameSite=Strict");
        Joined joined = joined(response);
        assertThat(joined.recoveryCode()).matches("^[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}$");
        assertThat(joined.sessionId()).isEqualTo(session.sessionId());
        assertThat(map(response.body()).get("stateVersion")).isEqualTo(0);

        assertThat(jdbc.queryForObject("SELECT alias FROM participants WHERE id = ?", String.class, joined.participantId()))
                .isEqualTo("Robo");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM participant_state WHERE participant_id = ? AND state_version = 0 "
                + "AND current_stage = 0", Integer.class, joined.participantId())).isEqualTo(1);
        assertThat(jdbc.queryForList("SELECT status FROM stage_progress WHERE participant_id = ? ORDER BY stage_no", String.class,
                joined.participantId())).containsExactly("LOCKED", "LOCKED");
        List<Map<String, Object>> credentials = jdbc.queryForList(
                "SELECT token_hash, recovery_hash FROM participant_credentials WHERE participant_id = ?", joined.participantId());
        assertThat(credentials).hasSize(1);
        assertThat((String) credentials.get(0).get("token_hash")).matches("^[0-9a-f]{64}$").isNotEqualTo(joined.token());
        assertThat((String) credentials.get(0).get("recovery_hash")).matches("^[0-9a-f]{64}$")
                .isNotEqualTo(joined.recoveryCode());
        assertThat(journalRows(joined.participantId(), "participant_joined")).isEqualTo(1);

        HttpResponse<String> beat = heartbeat(joined.token());

        assertThat(beat.statusCode()).as(beat.body()).isEqualTo(200);
        Map<String, Object> body = map(beat.body());
        assertThat(body.get("sessionVersion")).isEqualTo(1);
        assertThat(body.get("stateVersion")).isEqualTo(0);
        assertThat(body.get("serverTime")).isNotNull();
        assertThat(jdbc.queryForObject("SELECT last_seen_at IS NOT NULL FROM participants WHERE id = ?", Boolean.class,
                joined.participantId())).isTrue();
        assertThat(stateVersion(joined.participantId())).isEqualTo(0L);
    }

    @Test
    @DisplayName("I02 a second join with ROBO after Robo answers 409 ALIAS_TAKEN; a plain insert with the same lower-case alias is rejected by the index")
    void i02_aliasUniqueInsideASession() throws Exception {
        // red when the service check and the violation mapping are removed: the second join answers 500 or 201
        SessionFixture session = newSession();
        Joined first = join(session, "Robo");

        HttpResponse<String> second = post("/api/v1/join", joinBody(UUID.randomUUID(), session.sessionCode(), "ROBO", "Bolt"), null);

        assertThat(second.statusCode()).as(second.body()).isEqualTo(409);
        assertThat(problemCode(second)).isEqualTo("ALIAS_TAKEN");
        assertThat(participantCount(session.sessionId())).isEqualTo(1);
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO participants (id, session_id, alias, robot_name, join_command_id) VALUES (?, ?, ?, ?, ?)",
                UUID.randomUUID(), first.sessionId(), "rOBO", "Bolt", UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("I03 the same join twice answers 201 both times, the second with Idempotent-Replay, the same participant, a new recovery code; the first cookie dies")
    void i03_joinReplay() throws Exception {
        // red when the replay lookup is skipped: the second join answers ALIAS_TAKEN or creates a second participant
        SessionFixture session = newSession();
        String body = joinBody(UUID.randomUUID(), session.sessionCode(), "Robo", "Bolt");

        HttpResponse<String> first = post("/api/v1/join", body, null);
        HttpResponse<String> second = post("/api/v1/join", body, null);

        assertThat(first.statusCode()).as(first.body()).isEqualTo(201);
        assertThat(second.statusCode()).as(second.body()).isEqualTo(201);
        assertThat(first.headers().firstValue("Idempotent-Replay")).isEmpty();
        assertThat(second.headers().firstValue("Idempotent-Replay")).contains("true");
        Joined one = joined(first);
        Joined two = joined(second);
        assertThat(two.participantId()).isEqualTo(one.participantId());
        assertThat(two.recoveryCode()).isNotEqualTo(one.recoveryCode());
        assertThat(two.token()).isNotEqualTo(one.token());
        assertThat(participantCount(session.sessionId())).isEqualTo(1);
        assertThat(heartbeat(one.token()).statusCode()).isEqualTo(401);
        assertThat(heartbeat(two.token()).statusCode()).isEqualTo(200);
    }

    @Test
    @DisplayName("I05 an HTML alias answers 400 VALIDATION_FAILED, a listed alias 422 ALIAS_REJECTED, and 'Robo   Two  ' is stored as 'Robo Two'")
    void i05_validationAndSanitising() throws Exception {
        // red when AliasPolicy is skipped: the listed alias joins, or the stored alias keeps its inner spaces
        SessionFixture session = newSession();

        HttpResponse<String> html = post("/api/v1/join", joinBody(UUID.randomUUID(), session.sessionCode(), "<b>x</b>", "Bolt"), null);
        HttpResponse<String> listed = post("/api/v1/join", joinBody(UUID.randomUUID(), session.sessionCode(), "Fuck Bot", "Bolt"), null);
        HttpResponse<String> spaced = post("/api/v1/join", joinBody(UUID.randomUUID(), session.sessionCode(), "Robo   Two  ", "Bolt"), null);

        assertThat(html.statusCode()).as(html.body()).isEqualTo(400);
        assertThat(problemCode(html)).isEqualTo("VALIDATION_FAILED");
        assertThat(listed.statusCode()).as(listed.body()).isEqualTo(422);
        assertThat(problemCode(listed)).isEqualTo("ALIAS_REJECTED");
        assertThat(spaced.statusCode()).as(spaced.body()).isEqualTo(201);
        assertThat(jdbc.queryForObject("SELECT alias FROM participants WHERE id = ?", String.class, joined(spaced).participantId()))
                .isEqualTo("Robo Two");
        assertThat(participantCount(session.sessionId())).isEqualTo(1);
    }
}
