import { ApiProblem } from '@/services/httpClient';
import { aBoardRow, AN_AVATAR, aSession } from '@/test/uiKitBuilders';
import type { LeaderboardView, ProblemCode, ScreenSessionResponse, SessionSnapshot, SessionStatus } from '@/types';

/** Builders of the screen-app tests (docs: feature 15 test-plan.md). */

/** A screen token as the backend issues it: 43 URL-safe characters. */
export const TOKEN = 'T0kenAbCdEfGhIjKlMnOpQrStUvWxYz0123456789_-';

/** Id of the session of the screen tests. */
export const SESSION_ID = '0b6f6b8e-9f0c-4f0e-8a51-2f3a5c1d7e90';

/** Stage of a session in each status. */
const STAGE_OF: Record<SessionStatus, number> = { LOBBY: 0, ACTIVE: 1, FINISHED: 3, CANCELLED: 1 };

/** Fields of `aScreenSession` to change; `session` is merged into the built snapshot. */
export type ScreenSessionOverrides = Partial<Omit<ScreenSessionResponse, 'session'>> & { session?: Partial<SessionSnapshot> };

/**
 * The projector's view of a session.
 *
 * @param status - session status
 * @param overrides - fields to change
 */
export function aScreenSession(status: SessionStatus, overrides: ScreenSessionOverrides = {}): ScreenSessionResponse {
  const { session, ...rest } = overrides;
  return {
    session: { ...aSession(5), id: SESSION_ID, status, stage: STAGE_OF[status], ...session },
    joinUrl: 'https://neurorobot.example/player/join?code=ABC234',
    worldTitle: 'Робот-лабіринт',
    participantCount: 3,
    ...rest,
  };
}

/**
 * A board whose overall table has `n` rows at positions 1..n (alias `P<position>`).
 *
 * @param n - rows of the overall table
 * @param overrides - fields of the board to change
 */
export function aLongBoard(n: number, overrides: Partial<LeaderboardView> = {}): LeaderboardView {
  const nomination = (position: number): LeaderboardView['quality'][number] => ({
    position,
    participantId: `p-P${String(position)}`,
    alias: `P${String(position)}`,
    robotName: `Robot P${String(position)}`,
    avatar: AN_AVATAR,
    value: 100 - position,
  });
  const places = Array.from({ length: n }, (_v, i) => i + 1);
  return {
    sessionId: SESSION_ID,
    version: 3,
    final: false,
    preliminary: true,
    stage: 1,
    generatedAt: '2026-12-10T09:00:00Z',
    overall: places.map((position) => aBoardRow(position, `P${String(position)}`, 100 - position)),
    quality: places.slice(0, 8).map(nomination),
    speed: places.slice(0, 8).map(nomination),
    ...overrides,
  };
}

/**
 * The error a service call rejects with.
 *
 * @param status - HTTP status
 * @param code - problem code
 * @param retryAfterSeconds - `retryAfterSeconds` of the problem body
 */
export function aProblem(status: number, code: ProblemCode, retryAfterSeconds?: number): ApiProblem {
  return new ApiProblem({
    type: `urn:neurorobot:problem:${code.toLowerCase().replaceAll('_', '-')}`,
    title: code,
    status,
    code,
    ...(retryAfterSeconds === undefined ? {} : { retryAfterSeconds }),
  });
}
