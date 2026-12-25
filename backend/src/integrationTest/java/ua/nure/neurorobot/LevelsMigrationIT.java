package ua.nure.neurorobot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import ua.nure.neurorobot.support.AbstractIT;

/**
 * Rows I01 to I06: {@code V3__levels.sql} on a database that holds V2 rows. Every test migrates a schema of its own and
 * drops it, so {@code public} keeps the application's tables. Statements of a test run in a transaction that begins with
 * {@code SET LOCAL search_path}, so no pooled connection keeps the schema.
 */
class LevelsMigrationIT extends AbstractIT {

    private static final String PARTICIPANT = "20000000-0000-0000-0000-000000000004";
    private static final String MODEL = "30000000-0000-0000-0000-000000000004";
    private static final String SESSION = "10000000-0000-0000-0000-000000000004";

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private void migrate(String schema, String target) {
        Flyway.configure().dataSource(dataSource).schemas(schema).locations("classpath:db/migration").target(target).load()
                .migrate();
    }

    /** Runs the work in one transaction on the schema; rolled back when {@code rollback}. */
    private void inSchema(String schema, boolean rollback, Consumer<JdbcTemplate> work) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            jdbc.execute("SET LOCAL search_path TO " + schema);
            work.accept(jdbc);
            if (rollback) {
                status.setRollbackOnly();
            }
        });
    }

    private void loadV2Data(String schema) {
        inSchema(schema, false, template -> {
            Connection connection = DataSourceUtils.getConnection(dataSource);
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("db/levels/v2-data.sql"));
        });
    }

    private void migratedWithData(String schema) {
        migrate(schema, "2");
        loadV2Data(schema);
        migrate(schema, "3");
    }

    private void drop(String schema) {
        jdbc.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
    }

    private int count(String schema, String table) {
        Integer rows = jdbc.queryForObject("SELECT count(*) FROM " + schema + "." + table, Integer.class);
        return rows;
    }

    private void passes(String schema, String... statements) {
        inSchema(schema, true, template -> {
            for (String statement : statements) {
                template.execute(statement);
            }
        });
    }

    private void refused(String constraint, String schema, String... statements) {
        assertThatThrownBy(() -> passes(schema, statements))
                .as(statements[statements.length - 1])
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(constraint);
    }

    private static String sessionUpdate(String status, int stage) {
        String times = switch (status) {
            case "LOBBY" -> ", started_at = NULL";
            case "FINISHED", "CANCELLED" -> ", ended_at = now()";
            default -> "";
        };
        return "UPDATE game_sessions SET status = '" + status + "', current_stage = " + stage + times
                + " WHERE id = '" + SESSION + "'";
    }

    private static String stageProgress(int stage) {
        return "INSERT INTO stage_progress (participant_id, stage_no) VALUES ('" + PARTICIPANT + "', " + stage + ")";
    }

    private static String modelVersion(int stage) {
        return "INSERT INTO model_versions (participant_id, revision, stage_no, origin, architecture, parameters, parameters_sha256) "
                + "VALUES ('" + PARTICIPANT + "', 2, " + stage + ", 'INITIAL', '{}', '{}', repeat('c', 64))";
    }

    private static String trainingJob(int stage) {
        return "INSERT INTO training_jobs (participant_id, stage_no, input_model_id, pack_key, strategy, requested_episodes, cost, seed, "
                + "config, idempotency_key) VALUES ('" + PARTICIPANT + "', " + stage + ", '" + MODEL
                + "', 'train.small', 'EXPLORER', 30, 30, 1, '{}', 'probe')";
    }

    private static String attempt(int stage) {
        return "INSERT INTO attempts (participant_id, stage_no, attempt_no, model_id, world_key, world_version, environment_seed, "
                + "environment_digest, command_id, current_state) VALUES ('" + PARTICIPANT + "', " + stage + ", 2, '" + MODEL
                + "', 'other-world', '2.0.0', 1001, repeat('d', 64), gen_random_uuid(), '{}')";
    }

    private static String purchase(int stage) {
        return "INSERT INTO purchases (participant_id, stage_no, upgrade_key, kind, price, idempotency_key) VALUES ('"
                + PARTICIPANT + "', " + stage + ", 'sensor.probe', 'SENSOR', 0, 'probe')";
    }

    private static final String DELETE_SEEDED_JOB = "DELETE FROM training_jobs WHERE participant_id = '" + PARTICIPANT + "'";

    private static final String STAGE_FIVE_ATTEMPT = "INSERT INTO attempts (id, participant_id, stage_no, attempt_no, model_id, "
            + "world_key, world_version, environment_seed, environment_digest, command_id, status, end_reason, finished_at, "
            + "current_state, simulated_ticks, quality_score, speed_score, combined_score) VALUES "
            + "('50000000-0000-0000-0000-000000000009', '" + PARTICIPANT + "', 5, 1, '" + MODEL
            + "', 'other-world', '2.0.0', 1001, repeat('d', 64), gen_random_uuid(), 'SUCCESS', 'GOAL', now(), '{}', 9, 100, 100, 100)";

    private static final String DROP_BEST_FK = "ALTER TABLE best_stage_scores DROP CONSTRAINT fk_best_attempt_same_owner_stage";

    private static String bestScore(int stage) {
        return "INSERT INTO best_stage_scores (participant_id, stage_no, attempt_id, attempt_no, quality_score, speed_score, "
                + "combined_score, simulated_ticks, achieved_at) VALUES ('" + PARTICIPANT + "', " + stage
                + ", '50000000-0000-0000-0000-000000000009', 1, 100, 100, 100, 9, now())";
    }

    // red when: the DELETE FROM game_sessions of V3 is removed (the world row is then still referenced)
    @Test
    @DisplayName("I01 V3 removes the robotics 1.0.0 sessions with every row of theirs and keeps the other world")
    void I01_migrationOfV2Rows() {
        String schema = "levels_probe_1";
        try {
            migratedWithData(schema);

            Map<String, Integer> left = Map.ofEntries(
                    Map.entry("game_sessions", 1), Map.entry("participants", 1), Map.entry("stage_progress", 2),
                    Map.entry("model_versions", 1), Map.entry("participant_state", 1), Map.entry("training_jobs", 1),
                    Map.entry("attempts", 1), Map.entry("attempt_steps", 1), Map.entry("wallet_transactions", 1),
                    Map.entry("purchases", 1), Map.entry("best_stage_scores", 1), Map.entry("participant_credentials", 1),
                    Map.entry("session_control_events", 1), Map.entry("game_events", 1), Map.entry("command_receipts", 0),
                    Map.entry("training_episode_summaries", 0), Map.entry("admin_accounts", 3));
            left.forEach((table, rows) -> assertThat(count(schema, table)).as(table).isEqualTo(rows));
            assertThat(jdbc.queryForList("SELECT code FROM " + schema + ".game_sessions", String.class)).containsExactly("DDDDDD");
            assertThat(jdbc.queryForList("SELECT world_key || ' ' || world_version FROM " + schema + ".world_modules", String.class))
                    .containsExactly("other-world 2.0.0");
            for (String history : List.of(schema, "public")) {
                assertThat(jdbc.queryForObject("SELECT count(*) FROM " + history
                        + ".flyway_schema_history WHERE version = '3' AND success", Integer.class)).as(history).isEqualTo(1);
            }
        } finally {
            drop(schema);
        }
    }

    // red when: a new check of V3 has another name (ck_attempt_stage_no)
    @Test
    @DisplayName("I02 after V3 the stage checks are exactly the nine named ones")
    void I02_namedChecks() {
        String schema = "levels_probe_2";
        try {
            migratedWithData(schema);

            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT con.conname AS name, pg_get_constraintdef(con.oid) AS definition FROM pg_constraint con "
                            + "JOIN pg_namespace ns ON ns.oid = con.connamespace WHERE ns.nspname = ? AND con.contype = 'c' "
                            + "AND (pg_get_constraintdef(con.oid) LIKE '%stage\\_no%' "
                            + "OR pg_get_constraintdef(con.oid) LIKE '%current\\_stage%')", schema);
            // brackets and casts differ between PostgreSQL versions; names, bounds and branches do not
            Map<String, String> checks = rows.stream().collect(Collectors.toMap(
                    row -> (String) row.get("name"),
                    row -> ((String) row.get("definition")).replace("::text", "").replace("(", "").replace(")", "")));

            String stageNo = "CHECK stage_no >= 1 AND stage_no <= 5";
            assertThat(checks).containsExactlyInAnyOrderEntriesOf(Map.of(
                    "ck_session_current_stage", "CHECK current_stage >= 0 AND current_stage <= 6",
                    "ck_state_current_stage", "CHECK current_stage >= 0 AND current_stage <= 6",
                    "ck_session_stage_matches_status", "CHECK status = 'LOBBY' AND current_stage = 0 "
                            + "OR status = 'ACTIVE' AND current_stage >= 1 AND current_stage <= 5 "
                            + "OR status = 'FINISHED' AND current_stage >= 2 AND current_stage <= 6 OR status = 'CANCELLED'",
                    "ck_stage_progress_stage_no", stageNo,
                    "ck_model_versions_stage_no", stageNo,
                    "ck_training_jobs_stage_no", stageNo,
                    "ck_attempts_stage_no", stageNo,
                    "ck_purchases_stage_no", stageNo,
                    "ck_best_stage_scores_stage_no", stageNo));
        } finally {
            drop(schema);
        }
    }

    // red when: V3 keeps status = 'FINISHED' AND current_stage = 3
    @Test
    @DisplayName("I03 the session stage fits its status at both ends of every branch")
    void I03_sessionStageByStatus() {
        String schema = "levels_probe_3";
        try {
            migratedWithData(schema);
            String matches = "ck_session_stage_matches_status";
            String bounds = "ck_session_current_stage";

            passes(schema, sessionUpdate("LOBBY", 0));
            refused(matches, schema, sessionUpdate("LOBBY", 1));
            passes(schema, sessionUpdate("ACTIVE", 1));
            passes(schema, sessionUpdate("ACTIVE", 5));
            refused(matches, schema, sessionUpdate("ACTIVE", 0));
            refused(matches, schema, sessionUpdate("ACTIVE", 6));
            passes(schema, sessionUpdate("FINISHED", 2));
            passes(schema, sessionUpdate("FINISHED", 6));
            refused(matches, schema, sessionUpdate("FINISHED", 1));
            refused(bounds, schema, sessionUpdate("FINISHED", 7));
            passes(schema, sessionUpdate("CANCELLED", 0));
            passes(schema, sessionUpdate("CANCELLED", 6));
            refused(bounds, schema, sessionUpdate("CANCELLED", -1));
            refused(bounds, schema, sessionUpdate("CANCELLED", 7));
        } finally {
            drop(schema);
        }
    }

    // red when: V3 does not add ck_state_current_stage
    @Test
    @DisplayName("I04 the participant stage is 0 to 6")
    void I04_participantStage() {
        String schema = "levels_probe_4";
        try {
            migratedWithData(schema);
            String update = "UPDATE participant_state SET current_stage = %d WHERE participant_id = '" + PARTICIPANT + "'";

            passes(schema, update.formatted(0));
            passes(schema, update.formatted(6));
            refused("ck_state_current_stage", schema, update.formatted(-1));
            refused("ck_state_current_stage", schema, update.formatted(7));
        } finally {
            drop(schema);
        }
    }

    // red when: ck_purchases_stage_no is BETWEEN 1 AND 2
    @Test
    @DisplayName("I05 stage_no is 1 to 5 on the six tables that carry it")
    void I05_stageNumberOfTheSixTables() {
        String schema = "levels_probe_5";
        try {
            migratedWithData(schema);
            // stage 1 of stage_progress and best_stage_scores is a seeded row that survived V3
            assertThat(jdbc.queryForObject("SELECT count(*) FROM " + schema + ".stage_progress WHERE stage_no = 1",
                    Integer.class)).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM " + schema + ".best_stage_scores WHERE stage_no = 1",
                    Integer.class)).isEqualTo(1);

            passes(schema, stageProgress(5));
            passes(schema, modelVersion(1));
            passes(schema, modelVersion(5));
            passes(schema, DELETE_SEEDED_JOB, trainingJob(1));
            passes(schema, DELETE_SEEDED_JOB, trainingJob(5));
            passes(schema, attempt(1));
            passes(schema, attempt(5));
            passes(schema, purchase(1));
            passes(schema, purchase(5));
            passes(schema, STAGE_FIVE_ATTEMPT, bestScore(5));
            for (int stage : new int[] {0, 6}) {
                refused("ck_stage_progress_stage_no", schema, stageProgress(stage));
                refused("ck_model_versions_stage_no", schema, modelVersion(stage));
                refused("ck_training_jobs_stage_no", schema, DELETE_SEEDED_JOB, trainingJob(stage));
                refused("ck_attempts_stage_no", schema, attempt(stage));
                refused("ck_purchases_stage_no", schema, purchase(stage));
                refused("ck_best_stage_scores_stage_no", schema, STAGE_FIVE_ATTEMPT, DROP_BEST_FK, bestScore(stage));
            }
        } finally {
            drop(schema);
        }
    }

    // red when: V3 loses its guard on the number of dropped checks
    @Test
    @DisplayName("I06 V3 stops when it does not find the eight checks of V1, and leaves the schema at version 2")
    void I06_guard() {
        String schema = "levels_probe_6";
        try {
            migrate(schema, "2");
            jdbc.execute("ALTER TABLE " + schema + ".attempts DROP CONSTRAINT attempts_stage_no_check");

            assertThatThrownBy(() -> migrate(schema, "3"))
                    .isInstanceOf(FlywayException.class)
                    .hasMessageContaining("expected the 8 inline stage checks of V1 and found 7");

            assertThat(jdbc.queryForObject("SELECT count(*) FROM " + schema + ".flyway_schema_history WHERE version = '3'",
                    Integer.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM pg_constraint con JOIN pg_namespace ns ON ns.oid = con.connamespace "
                    + "WHERE ns.nspname = ? AND con.conname = 'stage_progress_stage_no_check'", Integer.class, schema)).isEqualTo(1);
        } finally {
            drop(schema);
        }
    }
}
