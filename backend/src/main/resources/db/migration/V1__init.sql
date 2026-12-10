-- NeuroRobot schema V1 (Flyway, PostgreSQL 18).
-- Source: master specification v1.0, appendix A (draft DDL v0.1), adapted and frozen as a contract.
--
-- Conventions
--   * All timestamps are timestamptz in UTC.
--   * Identifiers of the specification are kept (table and column names).
--   * Adaptations of the draft so that it runs and maps cleanly:
--       - no pgcrypto: gen_random_uuid() is built in;
--       - smallint -> integer and char(64) -> varchar(64) with a format check, so that Hibernate
--         (ddl-auto=validate) accepts plain Integer and String fields;
--       - jsonb columns are mapped with @JdbcTypeCode(SqlTypes.JSON);
--       - command ids are uuid; derived idempotency keys stay varchar(80).
--   * Seeds are limited to 0 .. 2^53-1 so that they survive JSON numbers in a browser.
--   * Rows of append-only tables cannot be updated (trigger nr_reject_update); they disappear only
--     through ON DELETE CASCADE when a whole session is purged.
--   * JSON documents are validated by the application against their schemaVersion, not by this DDL.

-- ---------------------------------------------------------------------------------------------
-- Helper functions
-- ---------------------------------------------------------------------------------------------

CREATE FUNCTION nr_reject_update() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    RAISE EXCEPTION 'table % is append-only: rows cannot be updated', TG_TABLE_NAME
        USING ERRCODE = 'restrict_violation';
END;
$$;

CREATE FUNCTION nr_attempts_keep_frozen_inputs() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    IF NEW.participant_id    IS DISTINCT FROM OLD.participant_id
        OR NEW.stage_no           IS DISTINCT FROM OLD.stage_no
        OR NEW.attempt_no         IS DISTINCT FROM OLD.attempt_no
        OR NEW.model_id           IS DISTINCT FROM OLD.model_id
        OR NEW.world_key          IS DISTINCT FROM OLD.world_key
        OR NEW.world_version      IS DISTINCT FROM OLD.world_version
        OR NEW.environment_seed   IS DISTINCT FROM OLD.environment_seed
        OR NEW.environment_digest IS DISTINCT FROM OLD.environment_digest
        OR NEW.command_id         IS DISTINCT FROM OLD.command_id THEN
        RAISE EXCEPTION 'attempt %: model, seed, world and numbering are frozen at start', OLD.id
            USING ERRCODE = 'restrict_violation';
    END IF;
    IF OLD.status <> 'RUNNING' THEN
        RAISE EXCEPTION 'attempt % is settled (%) and cannot change', OLD.id, OLD.status
            USING ERRCODE = 'restrict_violation';
    END IF;
    RETURN NEW;
END;
$$;

-- ---------------------------------------------------------------------------------------------
-- auth
-- ---------------------------------------------------------------------------------------------

-- admin_accounts: the single teacher account (role model later); created at startup from configuration.
CREATE TABLE admin_accounts (
    id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    username      varchar(80) NOT NULL UNIQUE,
    password_hash text        NOT NULL,
    active        boolean     NOT NULL DEFAULT true,
    created_at    timestamptz NOT NULL DEFAULT now()
);

-- admin_auth_sessions: opaque admin tokens (cookie nr_admin); only the SHA-256 hash is stored.
CREATE TABLE admin_auth_sessions (
    id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    admin_id     uuid        NOT NULL REFERENCES admin_accounts (id) ON DELETE CASCADE,
    token_hash   varchar(64) NOT NULL UNIQUE CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    expires_at   timestamptz NOT NULL,
    revoked_at   timestamptz,
    created_at   timestamptz NOT NULL DEFAULT now(),
    last_used_at timestamptz
);

CREATE INDEX ix_admin_sessions_admin ON admin_auth_sessions (admin_id);

-- ---------------------------------------------------------------------------------------------
-- worlds
-- ---------------------------------------------------------------------------------------------

-- world_modules: installed, immutable versions of thematic worlds; written only by WorldRegistry at startup.
CREATE TABLE world_modules (
    world_key      varchar(64) NOT NULL,
    world_version  varchar(32) NOT NULL,
    manifest       jsonb       NOT NULL,
    content_sha256 varchar(64) NOT NULL CHECK (content_sha256 ~ '^[0-9a-f]{64}$'),
    active         boolean     NOT NULL DEFAULT true,
    created_at     timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (world_key, world_version)
);

-- ---------------------------------------------------------------------------------------------
-- sessions
-- ---------------------------------------------------------------------------------------------

-- game_sessions: one class meeting: world, life cycle, stage, pause, versions, screen token, final table.
CREATE TABLE game_sessions (
    id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    code                varchar(12) NOT NULL UNIQUE CHECK (code ~ '^[A-HJ-NP-Z2-9]{6,12}$'),
    admin_id            uuid        NOT NULL REFERENCES admin_accounts (id),
    world_key           varchar(64) NOT NULL,
    world_version       varchar(32) NOT NULL,
    status              varchar(16) NOT NULL DEFAULT 'LOBBY'
        CHECK (status IN ('LOBBY', 'ACTIVE', 'FINISHED', 'CANCELLED')),
    current_stage       integer     NOT NULL DEFAULT 0 CHECK (current_stage BETWEEN 0 AND 3),
    paused              boolean     NOT NULL DEFAULT false,
    pause_started_at    timestamptz,
    pause_total_ms      bigint      NOT NULL DEFAULT 0 CHECK (pause_total_ms >= 0),
    pause_message       varchar(200),
    settings            jsonb       NOT NULL DEFAULT '{}'::jsonb,
    session_seed        bigint      NOT NULL CHECK (session_seed BETWEEN 0 AND 9007199254740991),
    screen_token_hash   varchar(64) NOT NULL UNIQUE CHECK (screen_token_hash ~ '^[0-9a-f]{64}$'),
    create_command_id   uuid        NOT NULL,
    state_version       bigint      NOT NULL DEFAULT 0 CHECK (state_version >= 0),
    leaderboard_version bigint      NOT NULL DEFAULT 0 CHECK (leaderboard_version >= 0),
    final_leaderboard   jsonb,
    created_at          timestamptz NOT NULL DEFAULT now(),
    started_at          timestamptz,
    ended_at            timestamptz,
    expires_at          timestamptz NOT NULL,
    FOREIGN KEY (world_key, world_version) REFERENCES world_modules (world_key, world_version),
    CONSTRAINT uq_session_create_command UNIQUE (admin_id, create_command_id),
    CONSTRAINT ck_session_pause_pair CHECK (paused = (pause_started_at IS NOT NULL)),
    CONSTRAINT ck_session_pause_only_active CHECK (NOT paused OR status = 'ACTIVE'),
    CONSTRAINT ck_session_pause_message CHECK (pause_message IS NULL OR paused),
    CONSTRAINT ck_session_stage_matches_status CHECK (
        (status = 'LOBBY' AND current_stage = 0)
            OR (status = 'ACTIVE' AND current_stage IN (1, 2))
            OR (status = 'FINISHED' AND current_stage = 3)
            OR status = 'CANCELLED'),
    CONSTRAINT ck_session_started CHECK (status IN ('LOBBY', 'CANCELLED') OR started_at IS NOT NULL),
    CONSTRAINT ck_session_ended CHECK ((status IN ('FINISHED', 'CANCELLED')) = (ended_at IS NOT NULL)),
    CONSTRAINT ck_session_final_table CHECK (final_leaderboard IS NULL OR status = 'FINISHED')
);

-- Invariant: one live session per admin.
CREATE UNIQUE INDEX uq_one_live_session_per_admin
    ON game_sessions (admin_id) WHERE status IN ('LOBBY', 'ACTIVE');

CREATE INDEX ix_sessions_expiration ON game_sessions (expires_at);

-- session_control_events: append-only log of teacher commands; also the idempotency store of admin commands.
CREATE TABLE session_control_events (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    session_id      uuid        NOT NULL REFERENCES game_sessions (id) ON DELETE CASCADE,
    admin_id        uuid        NOT NULL REFERENCES admin_accounts (id),
    event_type      varchar(32) NOT NULL
        CHECK (event_type IN ('CREATE', 'START', 'PAUSE', 'RESUME', 'UNLOCK', 'FINISH', 'CANCEL',
                              'SCREEN_TOKEN', 'EXPIRE')),
    command_id      uuid        NOT NULL,
    session_version bigint      NOT NULL CHECK (session_version >= 0),
    payload         jsonb       NOT NULL DEFAULT '{}'::jsonb,
    result_payload  jsonb       NOT NULL DEFAULT '{}'::jsonb,
    created_at      timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uq_control_event_command UNIQUE (session_id, command_id)
);

CREATE INDEX ix_control_events_session ON session_control_events (session_id, id);

CREATE TRIGGER trg_control_events_append_only
    BEFORE UPDATE ON session_control_events
    FOR EACH ROW EXECUTE FUNCTION nr_reject_update();

-- ---------------------------------------------------------------------------------------------
-- participants
-- ---------------------------------------------------------------------------------------------

-- participants: anonymous players of one session: alias, robot, avatar, life-cycle status, presence.
CREATE TABLE participants (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id      uuid        NOT NULL REFERENCES game_sessions (id) ON DELETE CASCADE,
    alias           varchar(32) NOT NULL CHECK (char_length(btrim(alias)) BETWEEN 2 AND 20),
    robot_name      varchar(32) NOT NULL CHECK (char_length(btrim(robot_name)) BETWEEN 2 AND 20),
    avatar          jsonb       NOT NULL DEFAULT '{}'::jsonb,
    status          varchar(16) NOT NULL DEFAULT 'JOINED'
        CHECK (status IN ('JOINED', 'READY', 'PLAYING', 'WAITING', 'FINISHED')),
    connected       boolean     NOT NULL DEFAULT false,
    join_command_id uuid        NOT NULL,
    joined_at       timestamptz NOT NULL DEFAULT now(),
    last_seen_at    timestamptz,
    CONSTRAINT uq_participant_session UNIQUE (id, session_id),
    CONSTRAINT uq_participant_join_command UNIQUE (session_id, join_command_id)
);

-- Aliases are unique inside a session, case-insensitively.
CREATE UNIQUE INDEX uq_participant_alias ON participants (session_id, lower(alias));

CREATE INDEX ix_participants_session ON participants (session_id);

-- participant_credentials: opaque player tokens (cookie nr_player) and the recovery code, hashes only.
CREATE TABLE participant_credentials (
    id             uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    participant_id uuid        NOT NULL,
    session_id     uuid        NOT NULL,
    token_hash     varchar(64) NOT NULL UNIQUE CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    recovery_hash  varchar(64) NOT NULL CHECK (recovery_hash ~ '^[0-9a-f]{64}$'),
    expires_at     timestamptz NOT NULL,
    revoked_at     timestamptz,
    created_at     timestamptz NOT NULL DEFAULT now(),
    last_used_at   timestamptz,
    FOREIGN KEY (participant_id, session_id) REFERENCES participants (id, session_id) ON DELETE CASCADE
);

CREATE INDEX ix_player_credentials_player ON participant_credentials (participant_id);

-- One usable token per participant: recovery rotates it.
CREATE UNIQUE INDEX uq_one_active_credential
    ON participant_credentials (participant_id) WHERE revoked_at IS NULL;

-- Recovery looks a participant up by (session, HMAC of the recovery code).
CREATE UNIQUE INDEX uq_recovery_code_per_session
    ON participant_credentials (session_id, recovery_hash) WHERE revoked_at IS NULL;

-- stage_progress: per participant and stage: open or closed, and the scored attempts used (limit 3).
CREATE TABLE stage_progress (
    participant_id uuid        NOT NULL REFERENCES participants (id) ON DELETE CASCADE,
    stage_no       integer     NOT NULL CHECK (stage_no IN (1, 2)),
    status         varchar(16) NOT NULL DEFAULT 'LOCKED'
        CHECK (status IN ('LOCKED', 'OPEN', 'WAITING', 'CLOSED')),
    attempts_used  integer     NOT NULL DEFAULT 0 CHECK (attempts_used BETWEEN 0 AND 3),
    unlocked_at    timestamptz,
    closed_at      timestamptz,
    version        bigint      NOT NULL DEFAULT 0,
    PRIMARY KEY (participant_id, stage_no),
    CONSTRAINT ck_stage_locked_untouched CHECK (status <> 'LOCKED' OR (attempts_used = 0 AND unlocked_at IS NULL))
);

-- ---------------------------------------------------------------------------------------------
-- models
-- ---------------------------------------------------------------------------------------------

-- model_versions: immutable snapshots of architecture and parameters; every change makes a new revision.
CREATE TABLE model_versions (
    id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    participant_id    uuid        NOT NULL REFERENCES participants (id) ON DELETE CASCADE,
    parent_model_id   uuid,
    revision          integer     NOT NULL CHECK (revision >= 1),
    stage_no          integer     NOT NULL CHECK (stage_no IN (1, 2)),
    origin            varchar(24) NOT NULL
        CHECK (origin IN ('INITIAL', 'ARCHITECTURE', 'MANUAL_WEIGHTS', 'TRAINED', 'ROLLBACK', 'UPGRADE')),
    architecture      jsonb       NOT NULL,
    parameters        jsonb       NOT NULL,
    parameters_sha256 varchar(64) NOT NULL CHECK (parameters_sha256 ~ '^[0-9a-f]{64}$'),
    meta              jsonb       NOT NULL DEFAULT '{}'::jsonb,
    created_at        timestamptz NOT NULL DEFAULT now(),
    UNIQUE (participant_id, revision),
    CONSTRAINT uq_model_owner UNIQUE (id, participant_id),
    CONSTRAINT fk_model_parent_same_owner
        FOREIGN KEY (parent_model_id, participant_id) REFERENCES model_versions (id, participant_id),
    CONSTRAINT ck_model_initial_has_no_parent CHECK ((origin = 'INITIAL') = (parent_model_id IS NULL))
);

CREATE INDEX ix_models_player_time ON model_versions (participant_id, created_at DESC);

-- Invariant: a scored attempt uses an immutable model version.
CREATE TRIGGER trg_model_versions_immutable
    BEFORE UPDATE ON model_versions
    FOR EACH ROW EXECUTE FUNCTION nr_reject_update();

-- participant_state: the mutable head of a player: stage, current model, balance, busy flags, version.
CREATE TABLE participant_state (
    participant_id         uuid PRIMARY KEY REFERENCES participants (id) ON DELETE CASCADE,
    current_stage          integer     NOT NULL DEFAULT 0 CHECK (current_stage BETWEEN 0 AND 3),
    current_model_id       uuid,
    wallet_balance         integer     NOT NULL DEFAULT 0 CHECK (wallet_balance >= 0),
    active_attempt_id      uuid,
    active_training_job_id uuid,
    state_version          bigint      NOT NULL DEFAULT 0 CHECK (state_version >= 0),
    updated_at             timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT fk_state_model_same_owner
        FOREIGN KEY (current_model_id, participant_id) REFERENCES model_versions (id, participant_id),
    -- Invariant: no training while a scored attempt runs, and the reverse.
    CONSTRAINT ck_state_one_activity CHECK (active_attempt_id IS NULL OR active_training_job_id IS NULL)
);

-- ---------------------------------------------------------------------------------------------
-- training
-- ---------------------------------------------------------------------------------------------

-- training_jobs: queue and result of reinforcement-learning runs: pack, strategy, cost, checkpoint.
CREATE TABLE training_jobs (
    id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    participant_id     uuid        NOT NULL REFERENCES participants (id) ON DELETE CASCADE,
    stage_no           integer     NOT NULL CHECK (stage_no IN (1, 2)),
    input_model_id     uuid        NOT NULL,
    output_model_id    uuid,
    pack_key           varchar(80) NOT NULL,
    strategy           varchar(24) NOT NULL
        CHECK (strategy IN ('EXPLORER', 'CAUTIOUS', 'REWARD_SEEKER')),
    status             varchar(16) NOT NULL DEFAULT 'QUEUED'
        CHECK (status IN ('QUEUED', 'RUNNING', 'PAUSED', 'COMPLETED', 'FAILED', 'CANCELLED')),
    requested_episodes integer     NOT NULL CHECK (requested_episodes BETWEEN 1 AND 500),
    completed_episodes integer     NOT NULL DEFAULT 0 CHECK (completed_episodes BETWEEN 0 AND 500),
    cost               integer     NOT NULL CHECK (cost >= 0),
    seed               bigint      NOT NULL CHECK (seed BETWEEN 0 AND 9007199254740991),
    config             jsonb       NOT NULL,
    checkpoint         jsonb,
    idempotency_key    varchar(80) NOT NULL,
    created_at         timestamptz NOT NULL DEFAULT now(),
    started_at         timestamptz,
    finished_at        timestamptz,
    error_code         varchar(80),
    UNIQUE (participant_id, idempotency_key),
    CONSTRAINT uq_training_owner UNIQUE (id, participant_id),
    CONSTRAINT fk_training_input_same_owner
        FOREIGN KEY (input_model_id, participant_id) REFERENCES model_versions (id, participant_id),
    CONSTRAINT fk_training_output_same_owner
        FOREIGN KEY (output_model_id, participant_id) REFERENCES model_versions (id, participant_id),
    CONSTRAINT ck_training_progress CHECK (completed_episodes <= requested_episodes),
    CONSTRAINT ck_training_finished CHECK (
        (status IN ('COMPLETED', 'FAILED', 'CANCELLED')) = (finished_at IS NOT NULL)),
    CONSTRAINT ck_training_output CHECK (output_model_id IS NULL OR status = 'COMPLETED')
);

CREATE INDEX ix_train_job_status ON training_jobs (status, created_at);

CREATE INDEX ix_train_job_player ON training_jobs (participant_id, stage_no, pack_key);

-- One unfinished training job per participant.
CREATE UNIQUE INDEX uq_one_active_training_per_player
    ON training_jobs (participant_id) WHERE status IN ('QUEUED', 'RUNNING', 'PAUSED');

-- training_episode_summaries: per-episode reward, steps and success, for the learning curve.
CREATE TABLE training_episode_summaries (
    job_id       uuid           NOT NULL REFERENCES training_jobs (id) ON DELETE CASCADE,
    episode_no   integer        NOT NULL CHECK (episode_no > 0),
    total_reward numeric(12, 4) NOT NULL,
    steps        integer        NOT NULL CHECK (steps >= 0),
    success      boolean        NOT NULL,
    recorded_at  timestamptz    NOT NULL DEFAULT now(),
    PRIMARY KEY (job_id, episode_no)
);

CREATE TRIGGER trg_training_episodes_append_only
    BEFORE UPDATE ON training_episode_summaries
    FOR EACH ROW EXECUTE FUNCTION nr_reject_update();

-- ---------------------------------------------------------------------------------------------
-- attempts
-- ---------------------------------------------------------------------------------------------

-- attempts: scored runs (at most 3 per stage): frozen model and seed, live state, mistakes, scores.
CREATE TABLE attempts (
    id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    participant_id      uuid           NOT NULL REFERENCES participants (id) ON DELETE CASCADE,
    stage_no            integer        NOT NULL CHECK (stage_no IN (1, 2)),
    attempt_no          integer        NOT NULL CHECK (attempt_no BETWEEN 1 AND 3),
    model_id            uuid           NOT NULL,
    world_key           varchar(64)    NOT NULL,
    world_version       varchar(32)    NOT NULL,
    environment_seed    bigint         NOT NULL CHECK (environment_seed BETWEEN 0 AND 9007199254740991),
    environment_digest  varchar(64)    NOT NULL CHECK (environment_digest ~ '^[0-9a-f]{64}$'),
    command_id          uuid           NOT NULL,
    status              varchar(16)    NOT NULL DEFAULT 'RUNNING'
        CHECK (status IN ('RUNNING', 'SUCCESS', 'FAILURE', 'ABORTED')),
    end_reason          varchar(24)
        CHECK (end_reason IN ('GOAL', 'LOOP', 'TICK_LIMIT', 'STAGE_CLOSED', 'SESSION_FINISHED')),
    started_at          timestamptz    NOT NULL DEFAULT now(),
    finished_at         timestamptz,
    current_state       jsonb          NOT NULL,
    state_version       integer        NOT NULL DEFAULT 0 CHECK (state_version >= 0),
    steps               integer        NOT NULL DEFAULT 0 CHECK (steps >= 0),
    mistakes            integer        NOT NULL DEFAULT 0 CHECK (mistakes >= 0),
    collisions          integer        NOT NULL DEFAULT 0 CHECK (collisions >= 0),
    dangerous_decisions integer        NOT NULL DEFAULT 0 CHECK (dangerous_decisions >= 0),
    other_mistakes      integer        NOT NULL DEFAULT 0 CHECK (other_mistakes >= 0),
    bonuses_collected   integer        NOT NULL DEFAULT 0 CHECK (bonuses_collected >= 0),
    simulated_ticks     integer CHECK (simulated_ticks >= 0),
    quality_score       numeric(6, 3) CHECK (quality_score BETWEEN 0 AND 100),
    speed_score         numeric(6, 3) CHECK (speed_score BETWEEN 0 AND 100),
    combined_score      numeric(6, 3) CHECK (combined_score BETWEEN 0 AND 100),
    reward_sum          numeric(12, 4) NOT NULL DEFAULT 0,
    coins_earned        integer        NOT NULL DEFAULT 0 CHECK (coins_earned >= 0),
    -- Invariant: at most 3 scored attempts per stage (attempt_no 1..3, unique per stage).
    UNIQUE (participant_id, stage_no, attempt_no),
    -- Invariant: a repeated start command does not spend a second attempt.
    CONSTRAINT uq_attempt_command UNIQUE (participant_id, command_id),
    CONSTRAINT uq_attempt_owner UNIQUE (id, participant_id),
    CONSTRAINT uq_attempt_owner_stage UNIQUE (id, participant_id, stage_no),
    FOREIGN KEY (world_key, world_version) REFERENCES world_modules (world_key, world_version),
    CONSTRAINT fk_attempt_model_same_owner
        FOREIGN KEY (model_id, participant_id) REFERENCES model_versions (id, participant_id),
    CONSTRAINT ck_attempt_mistake_sum CHECK (mistakes = collisions + dangerous_decisions + other_mistakes),
    CONSTRAINT ck_attempt_running CHECK (
        (status = 'RUNNING') = (finished_at IS NULL) AND (status = 'RUNNING') = (end_reason IS NULL)),
    CONSTRAINT ck_attempt_end_reason CHECK (
        status = 'RUNNING'
            OR (status = 'SUCCESS' AND end_reason = 'GOAL')
            OR (status = 'FAILURE' AND end_reason IN ('LOOP', 'TICK_LIMIT'))
            OR (status = 'ABORTED' AND end_reason IN ('STAGE_CLOSED', 'SESSION_FINISHED'))),
    -- A success carries all three scores and its ticks; a failure scores 0 and has no quality or speed.
    CONSTRAINT ck_attempt_scores CHECK (
        (status = 'SUCCESS' AND quality_score IS NOT NULL AND speed_score IS NOT NULL
            AND combined_score IS NOT NULL AND simulated_ticks IS NOT NULL)
            OR (status = 'FAILURE' AND quality_score IS NULL AND speed_score IS NULL AND combined_score = 0)
            OR (status IN ('RUNNING', 'ABORTED') AND quality_score IS NULL AND speed_score IS NULL
                AND combined_score IS NULL))
);

-- Invariant: one RUNNING attempt per participant.
CREATE UNIQUE INDEX uq_one_active_attempt_per_player
    ON attempts (participant_id) WHERE status = 'RUNNING';

CREATE INDEX ix_attempts_player_stage ON attempts (participant_id, stage_no, status);

-- Invariant: model, seed and numbering of an attempt never change; a settled attempt never changes.
CREATE TRIGGER trg_attempts_frozen_inputs
    BEFORE UPDATE ON attempts
    FOR EACH ROW EXECUTE FUNCTION nr_attempts_keep_frozen_inputs();

-- attempt_steps: every tick of a scored run: observation, action, Q-values, reward, resulting state.
CREATE TABLE attempt_steps (
    attempt_id      uuid           NOT NULL REFERENCES attempts (id) ON DELETE CASCADE,
    step_no         integer        NOT NULL CHECK (step_no >= 1),
    observation     jsonb          NOT NULL,
    action          varchar(60)    NOT NULL,
    q_values        jsonb          NOT NULL,
    reward          numeric(12, 4) NOT NULL,
    resulting_state jsonb          NOT NULL,
    events          jsonb          NOT NULL DEFAULT '[]'::jsonb,
    mistakes_delta  integer        NOT NULL DEFAULT 0 CHECK (mistakes_delta >= 0),
    PRIMARY KEY (attempt_id, step_no)
);

CREATE TRIGGER trg_attempt_steps_append_only
    BEFORE UPDATE ON attempt_steps
    FOR EACH ROW EXECUTE FUNCTION nr_reject_update();

-- ---------------------------------------------------------------------------------------------
-- wallet
-- ---------------------------------------------------------------------------------------------

-- wallet_transactions: immutable ledger of every grant and spend, with the balance after it.
CREATE TABLE wallet_transactions (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    participant_id  uuid        NOT NULL REFERENCES participants (id) ON DELETE CASCADE,
    amount          integer     NOT NULL CHECK (amount <> 0),
    balance_after   integer     NOT NULL CHECK (balance_after >= 0),
    reason          varchar(40) NOT NULL
        CHECK (reason IN ('START_BUDGET', 'ATTEMPT_PARTICIPATION', 'FIRST_SUCCESS', 'PERSONAL_BEST',
                          'BONUS_COLLECTED', 'TRAINING_PURCHASE', 'UPGRADE_PURCHASE', 'REFUND')),
    source_type     varchar(40) NOT NULL
        CHECK (source_type IN ('SESSION', 'ATTEMPT', 'TRAINING_JOB', 'PURCHASE')),
    source_id       uuid,
    idempotency_key varchar(80) NOT NULL,
    created_at      timestamptz NOT NULL DEFAULT now(),
    -- Invariant: a grant or a spend is applied once per idempotency key.
    UNIQUE (participant_id, idempotency_key),
    CONSTRAINT ck_wallet_sign CHECK (
        (reason IN ('TRAINING_PURCHASE', 'UPGRADE_PURCHASE')) = (amount < 0))
);

CREATE INDEX ix_wallet_player ON wallet_transactions (participant_id, created_at);

CREATE TRIGGER trg_wallet_transactions_append_only
    BEFORE UPDATE ON wallet_transactions
    FOR EACH ROW EXECUTE FUNCTION nr_reject_update();

-- purchases: every shop purchase (training packs and sensors), with its ledger row and resulting model.
CREATE TABLE purchases (
    id                    uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    participant_id        uuid        NOT NULL REFERENCES participants (id) ON DELETE CASCADE,
    stage_no              integer     NOT NULL CHECK (stage_no IN (1, 2)),
    upgrade_key           varchar(80) NOT NULL,
    kind                  varchar(16) NOT NULL CHECK (kind IN ('TRAINING_PACK', 'SENSOR')),
    price                 integer     NOT NULL CHECK (price >= 0),
    params                jsonb       NOT NULL DEFAULT '{}'::jsonb,
    wallet_transaction_id uuid UNIQUE REFERENCES wallet_transactions (id),
    resulting_model_id    uuid,
    idempotency_key       varchar(80) NOT NULL,
    created_at            timestamptz NOT NULL DEFAULT now(),
    -- Invariant: a repeated purchase command does not charge twice.
    UNIQUE (participant_id, idempotency_key),
    CONSTRAINT fk_purchase_model_same_owner
        FOREIGN KEY (resulting_model_id, participant_id) REFERENCES model_versions (id, participant_id),
    CONSTRAINT ck_purchase_paid CHECK (price = 0 OR wallet_transaction_id IS NOT NULL)
);

-- A sensor is bought at most once per participant; pack limits per stage are counted on this index.
CREATE UNIQUE INDEX uq_sensor_once ON purchases (participant_id, upgrade_key) WHERE kind = 'SENSOR';

CREATE INDEX ix_purchases_player_stage ON purchases (participant_id, stage_no, upgrade_key);

-- ---------------------------------------------------------------------------------------------
-- scores
-- ---------------------------------------------------------------------------------------------

-- best_stage_scores: the one best successful attempt per participant and stage (quality and speed together).
CREATE TABLE best_stage_scores (
    participant_id  uuid          NOT NULL REFERENCES participants (id) ON DELETE CASCADE,
    stage_no        integer       NOT NULL CHECK (stage_no IN (1, 2)),
    attempt_id      uuid          NOT NULL UNIQUE,
    attempt_no      integer       NOT NULL CHECK (attempt_no BETWEEN 1 AND 3),
    quality_score   numeric(6, 3) NOT NULL CHECK (quality_score BETWEEN 0 AND 100),
    speed_score     numeric(6, 3) NOT NULL CHECK (speed_score BETWEEN 0 AND 100),
    combined_score  numeric(6, 3) NOT NULL CHECK (combined_score BETWEEN 0 AND 100),
    simulated_ticks integer       NOT NULL CHECK (simulated_ticks > 0),
    achieved_at     timestamptz   NOT NULL,
    updated_at      timestamptz   NOT NULL DEFAULT now(),
    PRIMARY KEY (participant_id, stage_no),
    -- The best score points at an attempt of the same participant and the same stage.
    CONSTRAINT fk_best_attempt_same_owner_stage
        FOREIGN KEY (attempt_id, participant_id, stage_no)
            REFERENCES attempts (id, participant_id, stage_no)
);

-- ---------------------------------------------------------------------------------------------
-- idempotency and journal
-- ---------------------------------------------------------------------------------------------

-- command_receipts: stored answer of every player command, returned again when the command is repeated.
CREATE TABLE command_receipts (
    participant_id      uuid        NOT NULL REFERENCES participants (id) ON DELETE CASCADE,
    command_id          uuid        NOT NULL,
    command_type        varchar(60) NOT NULL,
    request_hash        varchar(64) NOT NULL CHECK (request_hash ~ '^[0-9a-f]{64}$'),
    response_status     integer     NOT NULL CHECK (response_status BETWEEN 200 AND 299),
    result_payload      jsonb       NOT NULL,
    state_version_after bigint      NOT NULL CHECK (state_version_after >= 0),
    created_at          timestamptz NOT NULL DEFAULT now(),
    -- Invariant: a command id is executed once per participant.
    PRIMARY KEY (participant_id, command_id)
);

-- game_events: append-only journal of domain events for analytics and diagnostics; never holds secrets.
CREATE TABLE game_events (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    session_id     uuid        NOT NULL REFERENCES game_sessions (id) ON DELETE CASCADE,
    participant_id uuid REFERENCES participants (id) ON DELETE CASCADE,
    actor          varchar(16) NOT NULL CHECK (actor IN ('PLAYER', 'ADMIN', 'SYSTEM')),
    event_type     varchar(60) NOT NULL,
    payload        jsonb       NOT NULL DEFAULT '{}'::jsonb,
    created_at     timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX ix_events_session_stream ON game_events (session_id, id);

CREATE INDEX ix_events_participant ON game_events (participant_id, created_at);

CREATE TRIGGER trg_game_events_append_only
    BEFORE UPDATE ON game_events
    FOR EACH ROW EXECUTE FUNCTION nr_reject_update();

-- ---------------------------------------------------------------------------------------------
-- Foreign keys that close cycles (their targets are created after participant_state)
-- ---------------------------------------------------------------------------------------------

ALTER TABLE participant_state
    ADD CONSTRAINT fk_state_active_attempt
        FOREIGN KEY (active_attempt_id, participant_id) REFERENCES attempts (id, participant_id);

ALTER TABLE participant_state
    ADD CONSTRAINT fk_state_active_training
        FOREIGN KEY (active_training_job_id, participant_id) REFERENCES training_jobs (id, participant_id);

-- Expired and finished sessions are purged by a scheduled job (DELETE FROM game_sessions ...);
-- every participant-owned row disappears through ON DELETE CASCADE.
