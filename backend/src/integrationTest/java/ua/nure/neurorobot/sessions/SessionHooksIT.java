package ua.nure.neurorobot.sessions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import ua.nure.neurorobot.sessions.model.GameSession;
import ua.nure.neurorobot.sessions.repository.GameSessionRepository;
import ua.nure.neurorobot.sessions.service.SessionLeaderboardStore;

/**
 * Rows I15 to I17: listeners that run inside the transaction of a command, as the later features will, see what they
 * rely on: the flushed version, the rollback of a failing listener, and the final table of the finishing transaction.
 */
@Import(SessionHooksItConfig.class)
class SessionHooksIT extends SessionItSupport {

    @Autowired
    private SessionLeaderboardStore store;

    @Autowired
    private GameSessionRepository sessions;

    @Autowired
    private PlatformTransactionManager transactionManager;

    // red when: the version source reads in a fresh transaction (the committed version 1 is read instead of the
    // flushed version 2 of the running command)
    @Test
    void I15_listenerInThePauseTransaction_readsTheNewVersionFromTheVersionSource() throws Exception {
        Created session = newSession();
        run(session.id(), "start", 0);
        SessionHooksItConfig.RECORD_PAUSE_VERSION.add(session.id());
        try {
            Json paused = pause(session.id(), 1, "hook");

            assertThat(paused.get("version").number()).isEqualTo(2);
            assertThat(SessionHooksItConfig.PAUSE_VERSIONS.get(session.id())).isEqualTo(2L);
            assertThat(versionInDb(session.id())).isEqualTo(2L);
        } finally {
            SessionHooksItConfig.RECORD_PAUSE_VERSION.remove(session.id());
            SessionHooksItConfig.PAUSE_VERSIONS.remove(session.id());
        }
    }

    // red when: the event is published outside the transaction or the failure is swallowed (the START row, the state or the
    // journal row survive a failing listener), or the receipt of the failed command is kept (the retry is a replay)
    @Test
    void I16_listenerThatThrowsOnSessionStarted_rollsBackTheWholeCommand() throws Exception {
        Created session = newSession();
        UUID commandId = UUID.randomUUID();
        String path = SESSIONS + "/" + session.id() + "/start";
        SessionHooksItConfig.FAIL_ON_START.add(session.id());
        try {
            HttpResponse<String> failed = adminPost(path, commandBody(commandId, 0));

            problem(failed, 500, "INTERNAL_ERROR");
            assertThat(statusInDb(session.id())).isEqualTo("LOBBY");
            assertThat(versionInDb(session.id())).isZero();
            assertThat(controlTypes(session.id())).containsExactly("CREATE");
            assertThat(journalTypes(session.id())).doesNotContain("session_started");
        } finally {
            SessionHooksItConfig.FAIL_ON_START.remove(session.id());
        }

        HttpResponse<String> retried = adminPost(path, commandBody(commandId, 0));

        assertThat(ok(retried).get("status").text()).isEqualTo("ACTIVE");
        assertThat(retried.headers().firstValue("Idempotent-Replay")).as("a real execution, not a replay").isEmpty();
    }

    // red when: the final table is lost or overwritten (the stale entity writes leaderboard_version and final_leaderboard
    // back: updatable = false removed), a second store passes, or the leaderboard version does not count up
    @Test
    void I17_listenerOnSessionFinished_storesTheFinalTableOnce_staleEntityCannotOverwriteLeaderboardFacts() throws Exception {
        Created session = newSession();
        run(session.id(), "start", 0);
        SessionHooksItConfig.STORE_ON_FINISH.add(session.id());
        try {
            run(session.id(), "finish", 1);
        } finally {
            SessionHooksItConfig.STORE_ON_FINISH.remove(session.id());
        }

        String stored = jdbc.queryForObject("SELECT CAST(final_leaderboard AS text) FROM game_sessions WHERE id = ?",
                String.class, session.id());
        assertThat(stored).isNotNull();
        assertThat(json(stored).get("t").number()).isEqualTo(1);
        assertThat(store.finalLeaderboard(session.id())).isPresent();
        assertThat(json(store.finalLeaderboard(session.id()).orElseThrow()).get("t").number()).isEqualTo(1);
        assertThatThrownBy(() -> store.storeFinalLeaderboard(session.id(), "{\"t\":2}")).isInstanceOf(IllegalStateException.class);
        assertThat(json(store.finalLeaderboard(session.id()).orElseThrow()).get("t").number()).as("stored once").isEqualTo(1);

        assertThat(store.nextLeaderboardVersion(session.id())).isEqualTo(1L);
        assertThat(store.nextLeaderboardVersion(session.id())).isEqualTo(2L);

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            GameSession entity = sessions.findById(session.id()).orElseThrow();
            assertThat(store.nextLeaderboardVersion(session.id())).isEqualTo(3L);
            entity.setExpiresAt(entity.getExpiresAt().plusSeconds(1));
        });

        assertThat(jdbc.queryForObject("SELECT leaderboard_version FROM game_sessions WHERE id = ?", Long.class, session.id()))
                .as("a stale entity flushed after the native increment").isEqualTo(3L);
        assertThat(jdbc.queryForObject("SELECT final_leaderboard IS NOT NULL FROM game_sessions WHERE id = ?", Boolean.class, session.id()))
                .isTrue();
    }
}
