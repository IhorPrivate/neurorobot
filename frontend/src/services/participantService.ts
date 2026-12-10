import { FEATURE } from '@/constants/features';
import type {
  HeartbeatResponse,
  JoinRequest,
  JoinResponse,
  ParticipantCommandResponse,
  PlayerSnapshot,
  ReadyRequest,
  RecoverRequest,
  RecoverResponse,
  SessionLookupResponse,
  StageCompleteRequest,
} from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/*
 * Module `participants`: session lookup, join, recovery, snapshot, readiness, presence.
 * Stubs of the skeleton: signatures are frozen (docs/architecture.md f.1), bodies belong to
 * feature/13-player-app. Every function returns the response body; a non-2xx answer rejects with
 * `ApiProblem`. Mutations await `ensureCsrf()` first. Paths are relative to /api/v1.
 */

/**
 * `GET /sessions/by-code/{code}` (operation `lookupSessionByCode`).
 * Public lookup for the join screen. Is this code valid and joinable, and which avatar options exist.
 *
 * @param code - session code typed by the pupil or read from the QR link
 */
export function lookupSessionByCode(code: string): Promise<SessionLookupResponse> {
  return notImplemented(FEATURE.PLAYER_APP, code);
}

/**
 * `POST /join` (operation `joinSession`).
 * Joins a session by code without an account. Sets the cookie nr_player.
 *
 * @param body - command with `commandId` only (no state exists yet), session code, alias, robot name and avatar
 */
export function joinSession(body: JoinRequest): Promise<JoinResponse> {
  return notImplemented(FEATURE.PLAYER_APP, body);
}

/**
 * `POST /recover` (operation `recoverParticipant`).
 * Returns to an existing participant with the personal recovery code. Rotates the token.
 *
 * @param body - session code and recovery code
 */
export function recoverParticipant(body: RecoverRequest): Promise<RecoverResponse> {
  return notImplemented(FEATURE.PLAYER_APP, body);
}

/**
 * `GET /player/me/snapshot` (operation `getPlayerSnapshot`).
 * Full authoritative state of the participant, for first load, reconnect and event gaps.
 */
export function getPlayerSnapshot(): Promise<PlayerSnapshot> {
  return notImplemented(FEATURE.PLAYER_APP);
}

/**
 * `POST /player/ready` (operation `setReady`).
 * Lobby readiness toggle (JOINED and READY).
 *
 * @param body - complete command with `commandId` and `expectedStateVersion`
 */
export function setReady(body: ReadyRequest): Promise<ParticipantCommandResponse> {
  return notImplemented(FEATURE.PLAYER_APP, body);
}

/**
 * `POST /player/heartbeat` (operation `heartbeat`).
 * Presence signal every 15 s; also returns the current versions so that a client with a dead socket notices a gap.
 */
export function sendHeartbeat(): Promise<HeartbeatResponse> {
  return notImplemented(FEATURE.PLAYER_APP);
}

/**
 * `POST /player/stage/complete` (operation `completeStage`).
 * The participant declares the current stage done and waits for the teacher (stage OPEN to WAITING).
 *
 * @param body - complete command with `commandId` and `expectedStateVersion`
 */
export function completeStage(body: StageCompleteRequest): Promise<ParticipantCommandResponse> {
  return notImplemented(FEATURE.PLAYER_APP, body);
}
