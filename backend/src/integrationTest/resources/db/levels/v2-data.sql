INSERT INTO admin_accounts (id, username, password_hash) VALUES ('00000000-0000-0000-0000-0000000000a1', 'teacher', 'x'), ('00000000-0000-0000-0000-0000000000a2', 'teacher2', 'x'), ('00000000-0000-0000-0000-0000000000a3', 'teacher3', 'x');
INSERT INTO world_modules (world_key, world_version, manifest, content_sha256) VALUES
 ('robotics', '1.0.0', '{}', repeat('a', 64)), ('other-world', '2.0.0', '{}', repeat('b', 64));
-- old-world sessions: finished (stage 3), active at stage 2 with a full set of rows, cancelled in the lobby
INSERT INTO game_sessions (id, code, admin_id, world_key, world_version, status, current_stage, session_seed, screen_token_hash, create_command_id, started_at, ended_at, expires_at, final_leaderboard)
VALUES ('10000000-0000-0000-0000-000000000001', 'AAAAAA', '00000000-0000-0000-0000-0000000000a1', 'robotics', '1.0.0', 'FINISHED', 3, 1, repeat('1', 64), gen_random_uuid(), now(), now(), now(), '{}'),
       ('10000000-0000-0000-0000-000000000002', 'BBBBBB', '00000000-0000-0000-0000-0000000000a1', 'robotics', '1.0.0', 'ACTIVE', 2, 1, repeat('2', 64), gen_random_uuid(), now(), NULL, now(), NULL),
       ('10000000-0000-0000-0000-000000000003', 'CCCCCC', '00000000-0000-0000-0000-0000000000a2', 'robotics', '1.0.0', 'CANCELLED', 0, 1, repeat('3', 64), gen_random_uuid(), NULL, now(), now(), NULL),
       ('10000000-0000-0000-0000-000000000004', 'DDDDDD', '00000000-0000-0000-0000-0000000000a3', 'other-world', '2.0.0', 'ACTIVE', 2, 1, repeat('4', 64), gen_random_uuid(), now(), NULL, now(), NULL);
INSERT INTO session_control_events (session_id, admin_id, event_type, command_id, session_version) VALUES
 ('10000000-0000-0000-0000-000000000002', '00000000-0000-0000-0000-0000000000a1', 'START', gen_random_uuid(), 1),
 ('10000000-0000-0000-0000-000000000004', '00000000-0000-0000-0000-0000000000a3', 'START', gen_random_uuid(), 1);
INSERT INTO participants (id, session_id, alias, robot_name, join_command_id) VALUES
 ('20000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000002', 'Anna', 'Robo', gen_random_uuid()),
 ('20000000-0000-0000-0000-000000000002', '10000000-0000-0000-0000-000000000001', 'Borys', 'Robo', gen_random_uuid()),
 ('20000000-0000-0000-0000-000000000004', '10000000-0000-0000-0000-000000000004', 'Dana', 'Robo', gen_random_uuid());
INSERT INTO participant_credentials (participant_id, session_id, token_hash, recovery_hash, expires_at) VALUES
 ('20000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000002', repeat('5', 64), repeat('6', 64), now()),
 ('20000000-0000-0000-0000-000000000004', '10000000-0000-0000-0000-000000000004', repeat('7', 64), repeat('8', 64), now());
INSERT INTO stage_progress (participant_id, stage_no, status, attempts_used, unlocked_at) VALUES
 ('20000000-0000-0000-0000-000000000001', 1, 'CLOSED', 1, now()), ('20000000-0000-0000-0000-000000000001', 2, 'OPEN', 1, now()),
 ('20000000-0000-0000-0000-000000000002', 1, 'CLOSED', 0, now()), ('20000000-0000-0000-0000-000000000002', 2, 'CLOSED', 0, now()),
 ('20000000-0000-0000-0000-000000000004', 1, 'CLOSED', 1, now()), ('20000000-0000-0000-0000-000000000004', 2, 'OPEN', 0, now());
INSERT INTO model_versions (id, participant_id, parent_model_id, revision, stage_no, origin, architecture, parameters, parameters_sha256) VALUES
 ('30000000-0000-0000-0000-000000000001', '20000000-0000-0000-0000-000000000001', NULL, 1, 1, 'INITIAL', '{}', '{}', repeat('c', 64)),
 ('30000000-0000-0000-0000-000000000011', '20000000-0000-0000-0000-000000000001', '30000000-0000-0000-0000-000000000001', 2, 2, 'TRAINED', '{}', '{}', repeat('c', 64)),
 ('30000000-0000-0000-0000-000000000002', '20000000-0000-0000-0000-000000000002', NULL, 1, 1, 'INITIAL', '{}', '{}', repeat('c', 64)),
 ('30000000-0000-0000-0000-000000000004', '20000000-0000-0000-0000-000000000004', NULL, 1, 1, 'INITIAL', '{}', '{}', repeat('c', 64));
INSERT INTO participant_state (participant_id, current_stage, current_model_id) VALUES
 ('20000000-0000-0000-0000-000000000001', 2, '30000000-0000-0000-0000-000000000011'),
 ('20000000-0000-0000-0000-000000000002', 3, '30000000-0000-0000-0000-000000000002'),
 ('20000000-0000-0000-0000-000000000004', 2, '30000000-0000-0000-0000-000000000004');
INSERT INTO training_jobs (id, participant_id, stage_no, input_model_id, output_model_id, pack_key, strategy, status, requested_episodes, completed_episodes, cost, seed, config, idempotency_key, finished_at) VALUES
 ('40000000-0000-0000-0000-000000000001', '20000000-0000-0000-0000-000000000001', 2, '30000000-0000-0000-0000-000000000001', '30000000-0000-0000-0000-000000000011', 'train.small', 'EXPLORER', 'COMPLETED', 30, 30, 30, 1, '{}', 'k1', now()),
 ('40000000-0000-0000-0000-000000000002', '20000000-0000-0000-0000-000000000001', 2, '30000000-0000-0000-0000-000000000011', NULL, 'train.small', 'EXPLORER', 'RUNNING', 30, 3, 30, 1, '{}', 'k2', NULL),
 ('40000000-0000-0000-0000-000000000004', '20000000-0000-0000-0000-000000000004', 2, '30000000-0000-0000-0000-000000000004', NULL, 'train.small', 'EXPLORER', 'QUEUED', 30, 0, 30, 1, '{}', 'k4', NULL);
INSERT INTO training_episode_summaries (job_id, episode_no, total_reward, steps, success) VALUES ('40000000-0000-0000-0000-000000000001', 1, 1, 9, true);
INSERT INTO attempts (id, participant_id, stage_no, attempt_no, model_id, world_key, world_version, environment_seed, environment_digest, command_id, status, end_reason, finished_at, current_state, simulated_ticks, quality_score, speed_score, combined_score) VALUES
 ('50000000-0000-0000-0000-000000000001', '20000000-0000-0000-0000-000000000001', 1, 1, '30000000-0000-0000-0000-000000000001', 'robotics', '1.0.0', 1001, repeat('d', 64), gen_random_uuid(), 'SUCCESS', 'GOAL', now(), '{}', 9, 100, 100, 100),
 ('50000000-0000-0000-0000-000000000004', '20000000-0000-0000-0000-000000000004', 1, 1, '30000000-0000-0000-0000-000000000004', 'other-world', '2.0.0', 1001, repeat('d', 64), gen_random_uuid(), 'SUCCESS', 'GOAL', now(), '{}', 9, 100, 100, 100);
INSERT INTO attempts (id, participant_id, stage_no, attempt_no, model_id, world_key, world_version, environment_seed, environment_digest, command_id, current_state) VALUES
 ('50000000-0000-0000-0000-000000000002', '20000000-0000-0000-0000-000000000001', 2, 1, '30000000-0000-0000-0000-000000000011', 'robotics', '1.0.0', 2002, repeat('d', 64), gen_random_uuid(), '{}');
UPDATE participant_state SET active_attempt_id = '50000000-0000-0000-0000-000000000002' WHERE participant_id = '20000000-0000-0000-0000-000000000001';
INSERT INTO attempt_steps (attempt_id, step_no, observation, action, q_values, reward, resulting_state) VALUES
 ('50000000-0000-0000-0000-000000000001', 1, '{}', 'MOVE_FORWARD', '[]', 0, '{}'), ('50000000-0000-0000-0000-000000000004', 1, '{}', 'MOVE_FORWARD', '[]', 0, '{}');
INSERT INTO wallet_transactions (id, participant_id, amount, balance_after, reason, source_type, idempotency_key) VALUES
 ('60000000-0000-0000-0000-000000000001', '20000000-0000-0000-0000-000000000001', 100, 100, 'START_BUDGET', 'SESSION', 'start'),
 ('60000000-0000-0000-0000-000000000002', '20000000-0000-0000-0000-000000000001', -30, 70, 'TRAINING_PURCHASE', 'PURCHASE', 'p1'),
 ('60000000-0000-0000-0000-000000000004', '20000000-0000-0000-0000-000000000004', 100, 100, 'START_BUDGET', 'SESSION', 'start');
INSERT INTO purchases (participant_id, stage_no, upgrade_key, kind, price, wallet_transaction_id, resulting_model_id, idempotency_key) VALUES
 ('20000000-0000-0000-0000-000000000001', 2, 'train.small', 'TRAINING_PACK', 30, '60000000-0000-0000-0000-000000000002', '30000000-0000-0000-0000-000000000011', 'p1'),
 ('20000000-0000-0000-0000-000000000004', 2, 'sensor.hazard_ahead', 'SENSOR', 0, NULL, NULL, 'p4');
INSERT INTO best_stage_scores (participant_id, stage_no, attempt_id, attempt_no, quality_score, speed_score, combined_score, simulated_ticks, achieved_at) VALUES
 ('20000000-0000-0000-0000-000000000001', 1, '50000000-0000-0000-0000-000000000001', 1, 100, 100, 100, 9, now()),
 ('20000000-0000-0000-0000-000000000004', 1, '50000000-0000-0000-0000-000000000004', 1, 100, 100, 100, 9, now());
INSERT INTO command_receipts (participant_id, command_id, command_type, request_hash, response_status, result_payload, state_version_after) VALUES
 ('20000000-0000-0000-0000-000000000001', gen_random_uuid(), 'X', repeat('e', 64), 200, '{}', 1);
INSERT INTO game_events (session_id, participant_id, actor, event_type) VALUES
 ('10000000-0000-0000-0000-000000000002', '20000000-0000-0000-0000-000000000001', 'PLAYER', 'x'), ('10000000-0000-0000-0000-000000000002', NULL, 'ADMIN', 'y'),
 ('10000000-0000-0000-0000-000000000004', '20000000-0000-0000-0000-000000000004', 'PLAYER', 'x');
