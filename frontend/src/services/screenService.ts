import { ensureCsrf, http } from '@/services/httpClient';
import { localizeWorldTitle } from '@/utils/worldTexts';
import type {
  LeaderboardView,
  ScreenAccessRequest,
  ScreenAccessResponse,
  ScreenSessionResponse,
} from '@/types';

/*
 * Public projector routes: token exchange, session view and leaderboard.
 * Every function returns the response body; a non-2xx answer rejects with `ApiProblem`.
 * Mutations await `ensureCsrf()` first. Paths are relative to /api/v1.
 */

/**
 * `POST /screen/{sessionId}/access` (operation `openScreenAccess`).
 * Exchanges the read-only screen token (from the screen URL) for the cookie nr_screen.
 *
 * @param sessionId - id of the session
 * @param body - the token read from the URL fragment
 */
export async function openScreenAccess(sessionId: string, body: ScreenAccessRequest): Promise<ScreenAccessResponse> {
  await ensureCsrf();
  const response = await http.post<ScreenAccessResponse>(`/screen/${encodeURIComponent(sessionId)}/access`, body);
  return response.data;
}

/**
 * `GET /screen/{sessionId}/session` (operation `getScreenSession`).
 * What the projector needs besides the leaderboard. Session state, join URL for the QR code, head count.
 *
 * @param sessionId - id of the session
 */
export async function getScreenSession(sessionId: string): Promise<ScreenSessionResponse> {
  const response = await http.get<ScreenSessionResponse>(`/screen/${encodeURIComponent(sessionId)}/session`);
  return { ...response.data, worldTitle: localizeWorldTitle(response.data.worldTitle) };
}

/**
 * `GET /screen/{sessionId}/leaderboard` (operation `getLeaderboard`).
 * Public leaderboard without secrets. Overall, quality and speed tables.
 *
 * @param sessionId - id of the session
 */
export async function getLeaderboard(sessionId: string): Promise<LeaderboardView> {
  const response = await http.get<LeaderboardView>(`/screen/${encodeURIComponent(sessionId)}/leaderboard`);
  return response.data;
}
