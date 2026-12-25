import { SCREEN_ACCESS_RETRY_MS, SCREEN_TEXTS } from '@/constants/screenTexts';
import type {
  LeaderboardRowDto,
  LeaderboardView,
  PresentationDto,
  ProblemCode,
  ScreenSessionResponse,
  SessionStatus,
} from '@/types';
import { levelsRun } from '@/utils/sessionLevels';

/** What the projector shows. */
export type ScreenPhase = 'connecting' | 'denied' | 'lobby' | 'live' | 'finished' | 'cancelled';

/** Key of the token in the URL fragment (`SCREEN_TOKEN_HASH_KEY` of `constants/routes.ts`, which the lint layers keep out of utils). */
const TOKEN_KEY = 'token';

/** Number of places that count as winners. */
const PODIUM_PLACES = 3;

/** Header labels by stage number; a stage without a label gives undefined. */
const STAGE_LABELS: Readonly<Record<number, string>> = SCREEN_TEXTS.STAGES;

/**
 * Reads the screen token from a URL fragment.
 *
 * @param hash - `location.hash`, for example `#token=abc`
 * @returns the token, or null when the key is missing or its value is empty
 */
export function readScreenToken(hash: string): string | null {
  const value = new URLSearchParams(hash.startsWith('#') ? hash.slice(1) : hash).get(TOKEN_KEY);
  return value === null || value === '' ? null : value;
}

/**
 * Whether an HTTP status of the token exchange is final (no retry).
 *
 * @param status - HTTP status, or null for a network error
 */
export function isFatalScreenStatus(status: number | null): boolean {
  return status === 400 || status === 401 || status === 403 || status === 404;
}

/**
 * Delay before the next try of the token exchange.
 *
 * @param failures - failed tries so far, at least 1
 * @param retryAfterSeconds - `Retry-After` of the server, when it sent one
 */
export function accessRetryDelayMs(failures: number, retryAfterSeconds: number | null): number {
  const index = Math.min(Math.max(failures, 1), SCREEN_ACCESS_RETRY_MS.length) - 1;
  const own = SCREEN_ACCESS_RETRY_MS[index] ?? 0;
  return Math.max(own, (retryAfterSeconds ?? 0) * 1000);
}

/**
 * The phase of the page.
 *
 * @param input - access state, the problem code of a lost access, and the session status
 */
export function screenPhase(input: {
  authorised: boolean;
  errorCode: ProblemCode | null;
  status: SessionStatus | null;
}): ScreenPhase {
  if (input.errorCode !== null) return 'denied';
  if (!input.authorised || input.status === null) return 'connecting';
  switch (input.status) {
    case 'LOBBY':
      return 'lobby';
    case 'ACTIVE':
      return 'live';
    case 'FINISHED':
      return 'finished';
    case 'CANCELLED':
      return 'cancelled';
  }
}

/**
 * Text for a refused access.
 *
 * @param code - problem code of the refusal
 */
export function deniedMessage(code: ProblemCode): string {
  if (code === 'SCREEN_TOKEN_INVALID' || code === 'VALIDATION_FAILED' || code === 'MALFORMED_REQUEST') {
    return SCREEN_TEXTS.TOKEN_INVALID;
  }
  if (code === 'SESSION_NOT_FOUND') return SCREEN_TEXTS.NOT_FOUND;
  return SCREEN_TEXTS.NOT_CONNECTED;
}

/**
 * Header label of a session's stage.
 *
 * @param status - status of the session; FINISHED gives the final label with the number of levels run
 * @param stage - 0 lobby, from 1 the level (`SessionSnapshot.stage`)
 * @returns the label, or null for the lobby
 */
export function stageLabel(status: SessionStatus, stage: number): string | null {
  if (status === 'FINISHED') return SCREEN_TEXTS.FINAL(levelsRun(status, stage));
  return stage > 2 ? null : (STAGE_LABELS[stage] ?? null);
}

/**
 * Number of pages of a table.
 *
 * @param rows - row count
 * @param pageSize - rows per page
 * @returns at least 1
 */
export function pageCount(rows: number, pageSize: number): number {
  return Math.max(1, Math.ceil(rows / Math.max(pageSize, 1)));
}

/**
 * People in the room: the larger of the session's count and the rows of the overall table.
 *
 * @param screen - the session view
 * @param leaderboard - the board, when known
 */
export function headCount(screen: ScreenSessionResponse, leaderboard: LeaderboardView | null): number {
  return Math.max(screen.participantCount, leaderboard?.overall.length ?? 0);
}

/**
 * One page of the overall table; the nominations stay as they are.
 *
 * @param board - the whole board
 * @param page - 0-based page number
 * @param pageSize - rows per page
 */
export function pageBoard(board: LeaderboardView, page: number, pageSize: number): LeaderboardView {
  const start = Math.max(page, 0) * pageSize;
  const ordered = board.overall.toSorted((a, b) => a.position - b.position);
  return { ...board, overall: ordered.slice(start, start + pageSize) };
}

/**
 * Rows of the final podium: places 1 to 3 (ties included), best first, only pupils with a successful
 * stage (those without one share a place that can be 1 to 3: FF-5).
 *
 * @param board - the board
 * @param max - most rows
 */
export function winners(board: LeaderboardView, max: number): LeaderboardRowDto[] {
  return board.overall
    .filter((row) => row.position <= PODIUM_PLACES && row.completedStages > 0)
    .toSorted((a, b) => a.position - b.position)
    .slice(0, max);
}

/**
 * The slide the projector shows in place of the lobby or the board.
 *
 * @param phase - the phase of the page
 * @param presentation - the presentation of the screen snapshot; absent means off
 * @returns the 0-based slide in the lobby or while live when one is on, else null
 */
export function deckIndex(phase: ScreenPhase, presentation: PresentationDto | undefined): number | null {
  if (phase !== 'lobby' && phase !== 'live') return null;
  return presentation?.slideIndex ?? null;
}
