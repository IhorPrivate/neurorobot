-- NeuroRobot schema V3 (feature 25 levels-contract): a world has up to five levels (robotics 1.1.0).
-- V1 and V2 are not edited. No new column and no manifest seed: the registry installs 1.1.0 at start-up.
--
--   * stage_no is 1..5 on the six tables that carry it.
--   * current_stage is 0..6: 0 lobby; ACTIVE: the open level, 1..5; FINISHED: the last level run plus one,
--     2..6; CANCELLED: unchanged. The levels a session ran are derived from status and current_stage.
--   * A finished session of robotics 1.0.0 stored stage 3 whatever the level it was finished at, so its
--     stage cannot be read by the new rule: these sessions go, with the world version they point at.

-- ---------------------------------------------------------------------------------------------
-- 1. Sessions of robotics 1.0.0 (every participant-owned row follows through ON DELETE CASCADE, as in
--    the purge job), then the installed world version itself.
-- ---------------------------------------------------------------------------------------------

DELETE FROM game_sessions WHERE world_key = 'robotics' AND world_version = '1.0.0';

DELETE FROM world_modules WHERE world_key = 'robotics' AND world_version = '1.0.0';

-- ---------------------------------------------------------------------------------------------
-- 2. The stage checks of V1 were written inline on their columns, so PostgreSQL named them itself
--    (<table>_<column>_check). They are found in the catalogue by table and column, whatever their
--    name is, and dropped; the migration stops when it does not find exactly the eight of V1.
--    ck_session_stage_matches_status spans two columns and is not touched here.
-- ---------------------------------------------------------------------------------------------

DO
$$
DECLARE
    old_check record;
    dropped   integer := 0;
BEGIN
    FOR old_check IN
        SELECT con.conrelid::regclass AS table_name, con.conname AS constraint_name
        FROM pg_constraint con
                 JOIN pg_attribute att ON att.attrelid = con.conrelid AND att.attnum = con.conkey[1]
        WHERE con.contype = 'c'
          AND cardinality(con.conkey) = 1
          AND ((att.attname = 'stage_no'
            AND con.conrelid IN ('stage_progress'::regclass, 'model_versions'::regclass, 'training_jobs'::regclass,
                                 'attempts'::regclass, 'purchases'::regclass, 'best_stage_scores'::regclass))
            OR (att.attname = 'current_stage'
                AND con.conrelid IN ('game_sessions'::regclass, 'participant_state'::regclass)))
        LOOP
            EXECUTE format('ALTER TABLE %s DROP CONSTRAINT %I', old_check.table_name, old_check.constraint_name);
            dropped := dropped + 1;
        END LOOP;
    IF dropped <> 8 THEN
        RAISE EXCEPTION 'V3 expected the 8 inline stage checks of V1 and found %', dropped;
    END IF;
END
$$;

-- ---------------------------------------------------------------------------------------------
-- 3. The new bounds, named.
-- ---------------------------------------------------------------------------------------------

ALTER TABLE game_sessions
    DROP CONSTRAINT ck_session_stage_matches_status;

ALTER TABLE game_sessions
    ADD CONSTRAINT ck_session_current_stage CHECK (current_stage BETWEEN 0 AND 6),
    ADD CONSTRAINT ck_session_stage_matches_status CHECK (
        (status = 'LOBBY' AND current_stage = 0)
            OR (status = 'ACTIVE' AND current_stage BETWEEN 1 AND 5)
            OR (status = 'FINISHED' AND current_stage BETWEEN 2 AND 6)
            OR status = 'CANCELLED');

ALTER TABLE participant_state
    ADD CONSTRAINT ck_state_current_stage CHECK (current_stage BETWEEN 0 AND 6);

ALTER TABLE stage_progress
    ADD CONSTRAINT ck_stage_progress_stage_no CHECK (stage_no BETWEEN 1 AND 5);

ALTER TABLE model_versions
    ADD CONSTRAINT ck_model_versions_stage_no CHECK (stage_no BETWEEN 1 AND 5);

ALTER TABLE training_jobs
    ADD CONSTRAINT ck_training_jobs_stage_no CHECK (stage_no BETWEEN 1 AND 5);

ALTER TABLE attempts
    ADD CONSTRAINT ck_attempts_stage_no CHECK (stage_no BETWEEN 1 AND 5);

ALTER TABLE purchases
    ADD CONSTRAINT ck_purchases_stage_no CHECK (stage_no BETWEEN 1 AND 5);

ALTER TABLE best_stage_scores
    ADD CONSTRAINT ck_best_stage_scores_stage_no CHECK (stage_no BETWEEN 1 AND 5);
