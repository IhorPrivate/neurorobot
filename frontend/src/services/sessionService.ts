import { ensureCsrf, http } from '@/services/httpClient';
import { localizeWorldTitle, localizeWorldView } from '@/utils/worldTexts';
import type {
  AdminDashboard,
  AdminSessionListResponse,
  CreateSessionRequest,
  CreateSessionResponse,
  PauseSessionRequest,
  PresentationCommandRequest,
  PresentationDto,
  ScreenTokenResponse,
  SessionCommandRequest,
  SessionSnapshot,
  UnlockStageRequest,
} from '@/types';

/*
 * Module `sessions`: session life cycle and teacher commands.
 * Docs/architecture.md f.1. Every function returns the response body; a non-2xx answer rejects with
 * `ApiProblem`. Mutations await `ensureCsrf()` first. Paths are relative to /api/v1.
 */

/**
 * `POST /admin/sessions` (operation `createSession`).
 * Creates a session in LOBBY with its join code and the read-only screen token.
 *
 * @param body - command with `commandId` only (no state exists yet), world key and version
 */
export async function createSession(body: CreateSessionRequest): Promise<CreateSessionResponse> {
  await ensureCsrf();
  const response = await http.post<CreateSessionResponse>('/admin/sessions', body);
  return response.data;
}

/**
 * `GET /admin/sessions` (operation `listAdminSessions`).
 * The teacher's sessions, newest first (at most 20); the live one, if any, is first.
 */
export async function listAdminSessions(): Promise<AdminSessionListResponse> {
  const response = await http.get<AdminSessionListResponse>('/admin/sessions');
  return {
    ...response.data,
    items: response.data.items.map((i) => ({ ...i, worldTitle: localizeWorldTitle(i.worldTitle) })),
  };
}

/**
 * `POST /admin/sessions/{sessionId}/start` (operation `startSession`).
 * LOBBY to ACTIVE, stage 1. Opens stage 1 for every participant.
 *
 * @param sessionId - id of the session
 * @param body - complete command; `expectedStateVersion` is the session version
 */
export async function startSession(sessionId: string, body: SessionCommandRequest): Promise<SessionSnapshot> {
  await ensureCsrf();
  const response = await http.post<SessionSnapshot>(`/admin/sessions/${encodeURIComponent(sessionId)}/start`, body);
  return response.data;
}

/**
 * `POST /admin/sessions/{sessionId}/pause` (operation `pauseSession`).
 * Global pause. Freezes simulations, training, purchases and model edits.
 *
 * @param sessionId - id of the session
 * @param body - complete command; `expectedStateVersion` is the session version
 */
export async function pauseSession(sessionId: string, body: PauseSessionRequest): Promise<SessionSnapshot> {
  await ensureCsrf();
  const response = await http.post<SessionSnapshot>(`/admin/sessions/${encodeURIComponent(sessionId)}/pause`, body);
  return response.data;
}

/**
 * `POST /admin/sessions/{sessionId}/resume` (operation `resumeSession`).
 * Ends the pause; frozen simulations and training continue from their checkpoints.
 *
 * @param sessionId - id of the session
 * @param body - complete command; `expectedStateVersion` is the session version
 */
export async function resumeSession(sessionId: string, body: SessionCommandRequest): Promise<SessionSnapshot> {
  await ensureCsrf();
  const response = await http.post<SessionSnapshot>(`/admin/sessions/${encodeURIComponent(sessionId)}/resume`, body);
  return response.data;
}

/**
 * `POST /admin/sessions/{sessionId}/unlock` (operation `unlockStage`).
 * Closes the current stage for everyone and opens the next one.
 *
 * @param sessionId - id of the session
 * @param body - complete command; `expectedStateVersion` is the session version
 */
export async function unlockStage(sessionId: string, body: UnlockStageRequest): Promise<SessionSnapshot> {
  await ensureCsrf();
  const response = await http.post<SessionSnapshot>(`/admin/sessions/${encodeURIComponent(sessionId)}/unlock`, body);
  return response.data;
}

/**
 * `POST /admin/sessions/{sessionId}/finish` (operation `finishSession`).
 * Ends the session and freezes the final leaderboard.
 *
 * @param sessionId - id of the session
 * @param body - complete command; `expectedStateVersion` is the session version
 */
export async function finishSession(sessionId: string, body: SessionCommandRequest): Promise<SessionSnapshot> {
  await ensureCsrf();
  const response = await http.post<SessionSnapshot>(`/admin/sessions/${encodeURIComponent(sessionId)}/finish`, body);
  return response.data;
}

/**
 * `POST /admin/sessions/{sessionId}/cancel` (operation `cancelSession`).
 * Abandons a LOBBY or ACTIVE session without a final table, so that a new one can be created.
 *
 * @param sessionId - id of the session
 * @param body - complete command; `expectedStateVersion` is the session version
 */
export async function cancelSession(sessionId: string, body: SessionCommandRequest): Promise<SessionSnapshot> {
  await ensureCsrf();
  const response = await http.post<SessionSnapshot>(`/admin/sessions/${encodeURIComponent(sessionId)}/cancel`, body);
  return response.data;
}

/**
 * `POST /admin/sessions/{sessionId}/screen-token` (operation `rotateScreenToken`).
 * Issues a new screen token and URL; the previous token and its cookies stop working.
 *
 * @param sessionId - id of the session
 */
export async function rotateScreenToken(sessionId: string): Promise<ScreenTokenResponse> {
  await ensureCsrf();
  const response = await http.post<ScreenTokenResponse>(`/admin/sessions/${encodeURIComponent(sessionId)}/screen-token`);
  return response.data;
}

/**
 * `GET /admin/sessions/{sessionId}/dashboard` (operation `getAdminDashboard`).
 * Authoritative teacher view. Session, participants, leaderboard, analytics, timer.
 *
 * @param sessionId - id of the session
 */
export async function getAdminDashboard(sessionId: string): Promise<AdminDashboard> {
  const response = await http.get<AdminDashboard>(`/admin/sessions/${encodeURIComponent(sessionId)}/dashboard`);
  return { ...response.data, world: localizeWorldView(response.data.world) };
}

/**
 * `GET /admin/sessions/{sessionId}/presentation` (operation `getPresentation`).
 * The presentation on the projector of the teacher's own session, read with the admin cookie (a
 * projector cookie of another session on the same device does not matter here).
 *
 * @param sessionId - id of the session
 * @returns the presentation; `slideIndex` null when it is off
 * @throws ApiProblem `FORBIDDEN` (403), `SESSION_NOT_FOUND` (404), `UNAUTHENTICATED` (401)
 */
export async function getPresentation(sessionId: string): Promise<PresentationDto> {
  const response = await http.get<PresentationDto>(`/admin/sessions/${encodeURIComponent(sessionId)}/presentation`);
  return response.data;
}

/**
 * `POST /admin/sessions/{sessionId}/presentation` (operation `setPresentation`).
 * Shows a slide of the lesson deck on the projector of the session, or takes the deck off; the
 * session version does not change.
 *
 * @param sessionId - id of the session
 * @param body - complete command; `expectedStateVersion` is the presentation version, `slideIndex` null takes it off
 * @returns the presentation after the command
 * @throws ApiProblem `STATE_VERSION_CONFLICT`, `COMMAND_ID_REUSED` or `SESSION_FINISHED` (409), `FORBIDDEN` (403), `SESSION_NOT_FOUND` (404)
 */
export async function setPresentation(sessionId: string, body: PresentationCommandRequest): Promise<PresentationDto> {
  await ensureCsrf();
  const response = await http.post<PresentationDto>(`/admin/sessions/${encodeURIComponent(sessionId)}/presentation`, body);
  return response.data;
}
