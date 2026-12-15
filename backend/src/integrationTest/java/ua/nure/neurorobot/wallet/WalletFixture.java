package ua.nure.neurorobot.wallet;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import ua.nure.neurorobot.support.SessionFixture;

/**
 * The rows a wallet test needs: a session (from {@link SessionFixture}), one participant with a participant_state row
 * (balance 0) and two model versions of that participant. Inserted with plain SQL; deleted in foreign-key order.
 *
 * @param session       the session rows
 * @param participantId the participant
 * @param modelId       first model version (INITIAL)
 * @param secondModelId second model version (UPGRADE), child of the first
 */
public record WalletFixture(SessionFixture session, UUID participantId, UUID modelId, UUID secondModelId) {

    /** Inserts the rows. */
    public static WalletFixture create(JdbcTemplate jdbc) {
        SessionFixture session = SessionFixture.create(jdbc, Instant.now().plus(4, ChronoUnit.HOURS));
        UUID participantId = UUID.randomUUID();
        UUID modelId = UUID.randomUUID();
        UUID secondModelId = UUID.randomUUID();
        String suffix = participantId.toString().substring(0, 8);
        jdbc.update("INSERT INTO participants (id, session_id, alias, robot_name, join_command_id) VALUES (?, ?, ?, ?, ?)",
                participantId, session.sessionId(), "it-" + suffix, "Bolt", UUID.randomUUID());
        jdbc.update("INSERT INTO participant_state (participant_id) VALUES (?)", participantId);
        String sha = (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", "");
        jdbc.update("INSERT INTO model_versions (id, participant_id, parent_model_id, revision, stage_no, origin, architecture, "
                + "parameters, parameters_sha256) VALUES (?, ?, NULL, 1, 1, 'INITIAL', '{}'::jsonb, '{}'::jsonb, ?)",
                modelId, participantId, sha);
        jdbc.update("INSERT INTO model_versions (id, participant_id, parent_model_id, revision, stage_no, origin, architecture, "
                + "parameters, parameters_sha256) VALUES (?, ?, ?, 2, 2, 'UPGRADE', '{}'::jsonb, '{}'::jsonb, ?)",
                secondModelId, participantId, modelId, sha);
        return new WalletFixture(session, participantId, modelId, secondModelId);
    }

    /** The session id. */
    public UUID sessionId() {
        return session.sessionId();
    }

    /** Removes the rows: purchases, ledger and models first (they reference each other), then the session. */
    public void delete(JdbcTemplate jdbc) {
        jdbc.update("DELETE FROM purchases WHERE participant_id = ?", participantId);
        jdbc.update("DELETE FROM wallet_transactions WHERE participant_id = ?", participantId);
        jdbc.update("DELETE FROM model_versions WHERE participant_id = ?", participantId);
        session.delete(jdbc);
    }
}
