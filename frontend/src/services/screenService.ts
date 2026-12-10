import { FEATURE } from '@/constants/features';
import type {
  LeaderboardView,
  ScreenAccessRequest,
  ScreenAccessResponse,
  ScreenSessionResponse,
} from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/*
 * Public projector routes: token exchange, session view and leaderboard.
 * Stubs of the skeleton: signatures are frozen (docs/architecture.md f.1), bodies belong to
 * feature/15-screen-app. Every function returns the response body; a non-2xx answer rejects with
 * `ApiProblem`. Mutations await `ensureCsrf()` first. Paths are relative to /api/v1.
 */

/**
 * `POST /screen/{sessionId}/access` (operation `openScreenAccess`).
 * Exchanges the read-only screen token (from the screen URL) for the cookie nr_screen.
 *
 * @param sessionId - id of the session
 * @param body - the token read from the URL fragment
 */
export function openScreenAccess(sessionId: string, body: ScreenAccessRequest): Promise<ScreenAccessResponse> {
  return notImplemented(FEATURE.SCREEN_APP, sessionId, body);
}

/**
 * `GET /screen/{sessionId}/session` (operation `getScreenSession`).
 * What the projector needs besides the leaderboard. Session state, join URL for the QR code, head count.
 *
 * @param sessionId - id of the session
 */
export function getScreenSession(sessionId: string): Promise<ScreenSessionResponse> {
  return notImplemented(FEATURE.SCREEN_APP, sessionId);
}

/**
 * `GET /screen/{sessionId}/leaderboard` (operation `getLeaderboard`).
 * Public leaderboard without secrets. Overall, quality and speed tables.
 *
 * @param sessionId - id of the session
 */
export function getLeaderboard(sessionId: string): Promise<LeaderboardView> {
  return notImplemented(FEATURE.SCREEN_APP, sessionId);
}
