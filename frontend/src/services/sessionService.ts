import { FEATURE } from '@/constants/features';
import type {
  AdminDashboard,
  AdminSessionListResponse,
  CreateSessionRequest,
  CreateSessionResponse,
  PauseSessionRequest,
  ScreenTokenResponse,
  SessionCommandRequest,
  SessionSnapshot,
  UnlockStageRequest,
} from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/*
 * Module `sessions`: session life cycle and teacher commands.
 * Stubs of the skeleton: signatures are frozen (docs/architecture.md f.1), bodies belong to
 * feature/14-admin-app. Every function returns the response body; a non-2xx answer rejects with
 * `ApiProblem`. Mutations await `ensureCsrf()` first. Paths are relative to /api/v1.
 */

/**
 * `POST /admin/sessions` (operation `createSession`).
 * Creates a session in LOBBY with its join code and the read-only screen token.
 *
 * @param body - command with `commandId` only (no state exists yet), world key and version
 */
export function createSession(body: CreateSessionRequest): Promise<CreateSessionResponse> {
  return notImplemented(FEATURE.ADMIN_APP, body);
}

/**
 * `GET /admin/sessions` (operation `listAdminSessions`).
 * The teacher's sessions, newest first (at most 20); the live one, if any, is first.
 */
export function listAdminSessions(): Promise<AdminSessionListResponse> {
  return notImplemented(FEATURE.ADMIN_APP);
}

/**
 * `POST /admin/sessions/{sessionId}/start` (operation `startSession`).
 * LOBBY to ACTIVE, stage 1. Opens stage 1 for every participant.
 *
 * @param sessionId - id of the session
 * @param body - complete command; `expectedStateVersion` is the session version
 */
export function startSession(sessionId: string, body: SessionCommandRequest): Promise<SessionSnapshot> {
  return notImplemented(FEATURE.ADMIN_APP, sessionId, body);
}

/**
 * `POST /admin/sessions/{sessionId}/pause` (operation `pauseSession`).
 * Global pause. Freezes simulations, training, purchases and model edits.
 *
 * @param sessionId - id of the session
 * @param body - complete command; `expectedStateVersion` is the session version
 */
export function pauseSession(sessionId: string, body: PauseSessionRequest): Promise<SessionSnapshot> {
  return notImplemented(FEATURE.ADMIN_APP, sessionId, body);
}

/**
 * `POST /admin/sessions/{sessionId}/resume` (operation `resumeSession`).
 * Ends the pause; frozen simulations and training continue from their checkpoints.
 *
 * @param sessionId - id of the session
 * @param body - complete command; `expectedStateVersion` is the session version
 */
export function resumeSession(sessionId: string, body: SessionCommandRequest): Promise<SessionSnapshot> {
  return notImplemented(FEATURE.ADMIN_APP, sessionId, body);
}

/**
 * `POST /admin/sessions/{sessionId}/unlock` (operation `unlockStage`).
 * Closes the current stage for everyone and opens the next one.
 *
 * @param sessionId - id of the session
 * @param body - complete command; `expectedStateVersion` is the session version
 */
export function unlockStage(sessionId: string, body: UnlockStageRequest): Promise<SessionSnapshot> {
  return notImplemented(FEATURE.ADMIN_APP, sessionId, body);
}

/**
 * `POST /admin/sessions/{sessionId}/finish` (operation `finishSession`).
 * Ends the session and freezes the final leaderboard.
 *
 * @param sessionId - id of the session
 * @param body - complete command; `expectedStateVersion` is the session version
 */
export function finishSession(sessionId: string, body: SessionCommandRequest): Promise<SessionSnapshot> {
  return notImplemented(FEATURE.ADMIN_APP, sessionId, body);
}

/**
 * `POST /admin/sessions/{sessionId}/cancel` (operation `cancelSession`).
 * Abandons a LOBBY or ACTIVE session without a final table, so that a new one can be created.
 *
 * @param sessionId - id of the session
 * @param body - complete command; `expectedStateVersion` is the session version
 */
export function cancelSession(sessionId: string, body: SessionCommandRequest): Promise<SessionSnapshot> {
  return notImplemented(FEATURE.ADMIN_APP, sessionId, body);
}

/**
 * `POST /admin/sessions/{sessionId}/screen-token` (operation `rotateScreenToken`).
 * Issues a new screen token and URL; the previous token and its cookies stop working.
 *
 * @param sessionId - id of the session
 */
export function rotateScreenToken(sessionId: string): Promise<ScreenTokenResponse> {
  return notImplemented(FEATURE.ADMIN_APP, sessionId);
}

/**
 * `GET /admin/sessions/{sessionId}/dashboard` (operation `getAdminDashboard`).
 * Authoritative teacher view. Session, participants, leaderboard, analytics, timer.
 *
 * @param sessionId - id of the session
 */
export function getAdminDashboard(sessionId: string): Promise<AdminDashboard> {
  return notImplemented(FEATURE.ADMIN_APP, sessionId);
}
