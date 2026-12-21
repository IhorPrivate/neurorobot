/** Route paths of docs/architecture.md section f.4. Absolute, for links and redirects. */
export const ROUTES = {
  ROOT: '/',
  PLAYER: '/player',
  PLAYER_JOIN: '/player/join',
  PLAYER_RECOVER: '/player/recover',
  PLAYER_PLAY: '/player/play',
  PLAYER_HISTORY: '/player/history',
  PLAYER_REPLAY: '/player/history/:attemptId',
  ADMIN: '/admin',
  ADMIN_LOGIN: '/admin/login',
  ADMIN_INSPECTOR: '/admin/participants/:participantId',
  ADMIN_LEADERBOARD: '/admin/leaderboard',
  ADMIN_GUIDE: '/admin/guide',
  SCREEN_ROOT: '/screen',
  SCREEN: '/screen/:sessionId',
  GUIDE: '/guide',
  GUIDE_LESSON: '/guide/lesson',
} as const;

/** Query parameter of `/player/join` that carries the session code of the QR link. */
export const JOIN_CODE_PARAM = 'code';

/** Key of the URL fragment of `/screen/:sessionId` that carries the screen token (`#token=`). */
export const SCREEN_TOKEN_HASH_KEY = 'token';

/**
 * Path of the replay page of one own attempt.
 *
 * @param attemptId - id of the attempt
 */
export function playerReplayPath(attemptId: string): string {
  return `${ROUTES.PLAYER_HISTORY}/${encodeURIComponent(attemptId)}`;
}

/**
 * Path of the teacher's inspector page of one participant.
 *
 * @param participantId - id of the participant
 */
export function adminInspectorPath(participantId: string): string {
  return `${ROUTES.ADMIN}/participants/${encodeURIComponent(participantId)}`;
}

/**
 * Path of the projector page of one session, without the token fragment.
 *
 * @param sessionId - id of the session
 */
export function screenPath(sessionId: string): string {
  return `${ROUTES.SCREEN_ROOT}/${encodeURIComponent(sessionId)}`;
}
