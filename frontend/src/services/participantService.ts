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
import { ensureCsrf, http } from '@/services/httpClient';
import { localizeWorldTitle, localizeWorldView } from '@/utils/worldTexts';

/*
 * Module `participants`: session lookup, join, recovery, snapshot, readiness, presence.
 * Signatures are frozen (docs/architecture.md f.1). Every function returns the response body; a non-2xx answer rejects with
 * `ApiProblem`. Mutations await `ensureCsrf()` first. Paths are relative to /api/v1.
 */

/**
 * `GET /sessions/by-code/{code}` (operation `lookupSessionByCode`).
 * Public lookup for the join screen. Is this code valid and joinable, and which avatar options exist.
 *
 * @param code - session code typed by the pupil or read from the QR link
 */
export function lookupSessionByCode(code: string): Promise<SessionLookupResponse> {
  return http
    .get<SessionLookupResponse>(`/sessions/by-code/${encodeURIComponent(code)}`)
    .then((r) => ({ ...r.data, worldTitle: localizeWorldTitle(r.data.worldTitle) }));
}

/**
 * `POST /join` (operation `joinSession`).
 * Joins a session by code without an account. Sets the cookie nr_player.
 *
 * @param body - command with `commandId` only (no state exists yet), session code, alias, robot name and avatar
 */
export async function joinSession(body: JoinRequest): Promise<JoinResponse> {
  await ensureCsrf();
  return (await http.post<JoinResponse>('/join', body)).data;
}

/**
 * `POST /recover` (operation `recoverParticipant`).
 * Returns to an existing participant with the personal recovery code. Rotates the token.
 *
 * @param body - session code and recovery code
 */
export async function recoverParticipant(body: RecoverRequest): Promise<RecoverResponse> {
  await ensureCsrf();
  return (await http.post<RecoverResponse>('/recover', body)).data;
}

/**
 * `GET /player/me/snapshot` (operation `getPlayerSnapshot`).
 * Full authoritative state of the participant, for first load, reconnect and event gaps.
 */
export function getPlayerSnapshot(): Promise<PlayerSnapshot> {
  return http
    .get<PlayerSnapshot>('/player/me/snapshot')
    .then((r) => ({ ...r.data, world: localizeWorldView(r.data.world) }));
}

/**
 * `POST /player/ready` (operation `setReady`).
 * Lobby readiness toggle (JOINED and READY).
 *
 * @param body - complete command with `commandId` and `expectedStateVersion`
 */
export async function setReady(body: ReadyRequest): Promise<ParticipantCommandResponse> {
  await ensureCsrf();
  return (await http.post<ParticipantCommandResponse>('/player/ready', body)).data;
}

/**
 * `POST /player/heartbeat` (operation `heartbeat`).
 * Presence signal every 15 s; also returns the current versions so that a client with a dead socket notices a gap.
 */
export async function sendHeartbeat(): Promise<HeartbeatResponse> {
  await ensureCsrf();
  return (await http.post<HeartbeatResponse>('/player/heartbeat')).data;
}

/**
 * `POST /player/stage/complete` (operation `completeStage`).
 * The participant declares the current stage done and waits for the teacher (stage OPEN to WAITING).
 *
 * @param body - complete command with `commandId` and `expectedStateVersion`
 */
export async function completeStage(body: StageCompleteRequest): Promise<ParticipantCommandResponse> {
  await ensureCsrf();
  return (await http.post<ParticipantCommandResponse>('/player/stage/complete', body)).data;
}
