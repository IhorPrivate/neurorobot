package ua.nure.neurorobot.sessions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.SecureRandom;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import ua.nure.neurorobot.sessions.service.SessionCodeGenerator;
import ua.nure.neurorobot.sessions.service.SessionExpiryJob;

/** Rows I22 and I23: the expiry job, and the constraints of the database behind the one-live-session and idempotency rules. */
class SessionExpiryIT extends SessionItSupport {

    private static final SecureRandom RANDOM = new SecureRandom();

    @Autowired
    private SessionExpiryJob job;

    private void expireInThePast(UUID sessionId) {
        jdbc.update("UPDATE game_sessions SET expires_at = now() - interval '1 hour' WHERE id = ?", sessionId);
    }

    private long expireRows(UUID sessionId) {
        return jdbc.queryForObject("SELECT count(*) FROM session_control_events WHERE session_id = ? AND event_type = 'EXPIRE'",
                Long.class, sessionId);
    }

    private List<Map<String, Object>> cancelJournal(UUID sessionId) {
        return jdbc.queryForList("SELECT actor FROM game_events WHERE session_id = ? AND event_type = 'session_cancelled'", sessionId);
    }

    // red when: the comparison with expires_at is turned round (future sessions are cancelled, past ones are not), a
    // FINISHED session is cancelled again, the EXPIRE row or the journal row (actor SYSTEM) is missing, or ended_at is not set
    @Test
    void I22_expireDue_cancelsPastLobbyAndActive_leavesFutureAndFinishedAlone() throws Exception {
        Admin activeAdmin = newAdmin();
        Admin futureAdmin = newAdmin();
        Admin finishedAdmin = newAdmin();
        Created lobbyDue = newSession();
        Created activeDue = newSession(activeAdmin);
        ok(command(activeAdmin, activeDue.id(), "start", 0));
        Created lobbyFuture = newSession(futureAdmin);
        Created finishedOld = newSession(finishedAdmin);
        ok(command(finishedAdmin, finishedOld.id(), "start", 0));
        ok(command(finishedAdmin, finishedOld.id(), "finish", 1));
        expireInThePast(lobbyDue.id());
        expireInThePast(activeDue.id());
        expireInThePast(finishedOld.id());

        job.expireDue();

        assertThat(statusInDb(lobbyDue.id())).isEqualTo("CANCELLED");
        assertThat(versionInDb(lobbyDue.id())).isEqualTo(1L);
        assertThat(jdbc.queryForObject("SELECT ended_at IS NOT NULL AND current_stage = 0 FROM game_sessions WHERE id = ?",
                Boolean.class, lobbyDue.id())).isTrue();
        assertThat(controlTypes(lobbyDue.id())).containsExactly("CREATE", "EXPIRE");
        assertThat(jdbc.queryForObject("SELECT admin_id FROM session_control_events WHERE session_id = ? AND event_type = 'EXPIRE'",
                UUID.class, lobbyDue.id())).isEqualTo(admin.id());
        assertThat(cancelJournal(lobbyDue.id())).extracting(row -> row.get("actor")).containsExactly("SYSTEM");

        assertThat(statusInDb(activeDue.id())).isEqualTo("CANCELLED");
        assertThat(versionInDb(activeDue.id())).isEqualTo(2L);
        assertThat(jdbc.queryForObject("SELECT ended_at IS NOT NULL AND current_stage = 1 FROM game_sessions WHERE id = ?",
                Boolean.class, activeDue.id())).isTrue();
        assertThat(expireRows(activeDue.id())).isEqualTo(1);
        assertThat(cancelJournal(activeDue.id())).extracting(row -> row.get("actor")).containsExactly("SYSTEM");

        assertThat(statusInDb(lobbyFuture.id())).isEqualTo("LOBBY");
        assertThat(expireRows(lobbyFuture.id())).isZero();
        assertThat(statusInDb(finishedOld.id())).isEqualTo("FINISHED");
        assertThat(versionInDb(finishedOld.id())).isEqualTo(2L);
        assertThat(expireRows(finishedOld.id())).isZero();
        assertThat(cancelJournal(finishedOld.id())).isEmpty();
    }

    private void insertLiveSession(UUID adminId) {
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < 6; i++) {
            code.append(SessionCodeGenerator.ALPHABET.charAt(RANDOM.nextInt(SessionCodeGenerator.ALPHABET.length())));
        }
        jdbc.update("INSERT INTO game_sessions (id, code, admin_id, world_key, world_version, session_seed, screen_token_hash, "
                        + "create_command_id, expires_at) VALUES (?, ?, ?, 'robotics', '1.1.0', 1, ?, ?, now() + interval '4 hours')",
                UUID.randomUUID(), code.toString(), adminId, sha256(UUID.randomUUID().toString()), UUID.randomUUID());
    }

    // red when: CANCEL from LOBBY changes the stage or forgets ended_at / the version; and (in a scratch branch only)
    // when the partial unique index uq_one_live_session_per_admin is dropped, the second live row is accepted
    @Test
    void I23_cancelFromLobby_andTheDatabaseBackstops_secondLiveSessionAndDuplicateControlCommand() throws Exception {
        Created lobby = newSession();

        Json cancelled = run(lobby.id(), "cancel", 0);

        assertThat(cancelled.get("status").text()).isEqualTo("CANCELLED");
        assertThat(cancelled.get("stage").number()).isZero();
        assertThat(cancelled.get("version").number()).isEqualTo(1);
        assertThat(cancelled.get("endedAt").isNull()).isFalse();
        assertThat(jdbc.queryForObject("SELECT ended_at IS NOT NULL FROM game_sessions WHERE id = ?", Boolean.class, lobby.id())).isTrue();

        Created live = newSession();
        assertThatThrownBy(() -> insertLiveSession(admin.id())).isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_one_live_session_per_admin");

        UUID createCommand = jdbc.queryForObject("SELECT command_id FROM session_control_events WHERE session_id = ? AND event_type = 'CREATE'",
                UUID.class, live.id());
        assertThatThrownBy(() -> jdbc.update("INSERT INTO session_control_events (session_id, admin_id, event_type, command_id, "
                + "session_version) VALUES (?, ?, 'START', ?, 1)", live.id(), admin.id(), createCommand))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("uq_control_event_command");
    }
}
