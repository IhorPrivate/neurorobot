import { describe, expect, it } from 'vitest';

import { SCREEN_TEXTS } from '@/constants/screenTexts';
import { SCREEN_TOKEN_HASH_KEY } from '@/constants/routes';
import { aBoard, aBoardRow } from '@/test/uiKitBuilders';
import { aLongBoard, aScreenSession } from '@/test/screenBuilders';
import type { ProblemCode } from '@/types';

import {
  accessRetryDelayMs,
  deckIndex,
  deniedMessage,
  headCount,
  isFatalScreenStatus,
  pageBoard,
  pageCount,
  readScreenToken,
  screenPhase,
  stageLabel,
  winners,
} from './screenView';

describe('screenView', () => {
  // Red when the whole fragment is returned instead of the value of the key.
  it('T01 readScreenToken reads the token from the fragment only', () => {
    expect(readScreenToken('#token=abc')).toBe('abc');
    expect(readScreenToken('#a=1&token=x')).toBe('x');
    for (const hash of ['', '#', '#token=', '#foo=1']) expect(readScreenToken(hash)).toBeNull();
  });

  // Red when the util's local key drifts from the key of routes.ts.
  it('T41 readScreenToken reads the key SCREEN_TOKEN_HASH_KEY of routes.ts', () => {
    expect(readScreenToken(`#${SCREEN_TOKEN_HASH_KEY}=abc`)).toBe('abc');
  });

  // Red when 5xx counts as fatal (an outage would stop the projector for good).
  it('T02 isFatalScreenStatus: 400, 401, 403, 404 are final; outages and 429 are not', () => {
    for (const status of [400, 401, 403, 404]) expect(isFatalScreenStatus(status)).toBe(true);
    for (const status of [409, 429, 500, 501, 503, null]) expect(isFatalScreenStatus(status)).toBe(false);
  });

  // Red when Retry-After is ignored.
  it('T03 accessRetryDelayMs grows to 30 s and honours retryAfterSeconds', () => {
    expect([1, 2, 3, 4, 5, 6].map((n) => accessRetryDelayMs(n, null))).toEqual([2000, 5000, 10000, 30000, 30000, 30000]);
    expect(accessRetryDelayMs(1, 60)).toBe(60000);
    expect(accessRetryDelayMs(2, 1)).toBe(5000);
  });

  // Red when CANCELLED is mapped to finished.
  it('T04 screenPhase maps the state to a view', () => {
    const base = { authorised: true, errorCode: null, status: null } as const;
    expect(screenPhase({ ...base, errorCode: 'UNAUTHENTICATED', status: 'ACTIVE' })).toBe('denied');
    expect(screenPhase({ ...base, authorised: false, status: 'ACTIVE' })).toBe('connecting');
    expect(screenPhase({ ...base })).toBe('connecting');
    expect(screenPhase({ ...base, status: 'LOBBY' })).toBe('lobby');
    expect(screenPhase({ ...base, status: 'ACTIVE' })).toBe('live');
    expect(screenPhase({ ...base, status: 'FINISHED' })).toBe('finished');
    expect(screenPhase({ ...base, status: 'CANCELLED' })).toBe('cancelled');
  });

  // Red when every code gets the generic text.
  it('T05 deniedMessage names the reason; stageLabel names the stage', () => {
    const codes: Array<[ProblemCode, string]> = [
      ['SCREEN_TOKEN_INVALID', SCREEN_TEXTS.TOKEN_INVALID],
      ['VALIDATION_FAILED', SCREEN_TEXTS.TOKEN_INVALID],
      ['MALFORMED_REQUEST', SCREEN_TEXTS.TOKEN_INVALID],
      ['SESSION_NOT_FOUND', SCREEN_TEXTS.NOT_FOUND],
      ['UNAUTHENTICATED', SCREEN_TEXTS.NOT_CONNECTED],
      ['FORBIDDEN', SCREEN_TEXTS.NOT_CONNECTED],
    ];
    for (const [code, text] of codes) expect(deniedMessage(code)).toBe(text);
    expect(stageLabel('LOBBY', 0)).toBeNull();
    expect([1, 2, 3].map((n) => stageLabel('ACTIVE', n))).toEqual([SCREEN_TEXTS.STAGES[1], SCREEN_TEXTS.STAGES[2], SCREEN_TEXTS.STAGES[3]]);
  });

  // Red when the final label holds the stage instead of the levels run (`FINAL(stage)`).
  it('U04 stageLabel by status: levels 1 to 5 while active, the final label with the levels run, the stage when cancelled', () => {
    expect([1, 2, 3, 4, 5].map((n) => stageLabel('ACTIVE', n))).toEqual([1, 2, 3, 4, 5].map((n) => SCREEN_TEXTS.STAGES[n as 1 | 2 | 3 | 4 | 5]));
    expect(stageLabel('LOBBY', 0)).toBeNull();
    expect(stageLabel('ACTIVE', 7)).toBeNull();
    expect(stageLabel('FINISHED', 2)).toBe(SCREEN_TEXTS.FINAL(1));
    expect(stageLabel('FINISHED', 3)).toBe(SCREEN_TEXTS.FINAL(2));
    expect(stageLabel('FINISHED', 6)).toBe(SCREEN_TEXTS.FINAL(5));
    expect(stageLabel('CANCELLED', 3)).toBe(SCREEN_TEXTS.STAGES[3]);
  });

  // Red when only participantCount is used.
  it('T06 headCount is the larger of participantCount and the overall rows', () => {
    const screen = aScreenSession('LOBBY', { participantCount: 3 });
    expect(headCount(screen, aLongBoard(5))).toBe(5);
    expect(headCount(screen, aLongBoard(2))).toBe(3);
    expect(headCount(screen, null)).toBe(3);
  });

  // Red when the rows are sliced before sorting by position.
  it('T07 pageBoard slices the sorted overall table; pageCount is at least 1', () => {
    const board = aLongBoard(25);
    const shuffled = { ...board, overall: board.overall.toReversed() };
    const page = pageBoard(shuffled, 1, 10);
    expect(page.overall.map((r) => r.position)).toEqual([11, 12, 13, 14, 15, 16, 17, 18, 19, 20]);
    expect(page.quality).toEqual(board.quality);
    expect(page.speed).toEqual(board.speed);
    expect([0, 10, 11, 30].map((n) => pageCount(n, 10))).toEqual([1, 1, 2, 3]);
  });

  // Red when ties are cut (position <= 2, or one row per place).
  it('T08 winners keeps every row of places 1 to 3, at most max', () => {
    const template = aBoardRow(1, 'X', 1);
    const rows = (places: number[]) => places.map((p, i) => ({ ...template, position: p, participantId: `p${String(i)}` }));
    const pick = (places: number[], max: number) => winners({ ...aBoard(), overall: rows(places) }, max).map((r) => r.position);
    expect(pick([1, 1, 3, 4], 6)).toEqual([1, 1, 3]);
    expect(pick([1, 1, 1, 1, 1, 1, 1], 6)).toHaveLength(6);
    expect(pick([], 6)).toEqual([]);
  });

  // Red when `completedStages > 0` is dropped: pupils without a success share a place of 1 to 3 and fill the podium with 0.000.
  it('FT-10 winners leaves out pupils without a successful stage, whatever their place', () => {
    const template = aBoardRow(1, 'X', 1);
    const row = (position: number, completedStages: number, i: number) => ({ ...template, position, completedStages, participantId: `p${String(i)}` });
    const two = [row(1, 2, 0), row(2, 18, 1), ...Array.from({ length: 18 }, (_v, i) => row(3, 0, i + 2))];
    expect(winners({ ...aBoard(), overall: two }, 6).map((r) => r.participantId)).toEqual(['p0', 'p1']);
    const none = Array.from({ length: 20 }, (_v, i) => row(1, 0, i));
    expect(winners({ ...aBoard(), overall: none }, 6)).toEqual([]);
  });

  // Red when the phase condition is dropped, so a finished or connecting page keeps the deck.
  it('F05 deckIndex gives the slide in lobby and live, null for the other phases, a null slide and a missing field', () => {
    const on = { slideIndex: 4, version: 2 };
    expect(deckIndex('lobby', on)).toBe(4);
    expect(deckIndex('live', on)).toBe(4);
    expect(deckIndex('lobby', { slideIndex: 0, version: 1 })).toBe(0);
    for (const phase of ['finished', 'cancelled', 'connecting', 'denied'] as const) expect(deckIndex(phase, on)).toBeNull();
    expect(deckIndex('lobby', { slideIndex: null, version: 3 })).toBeNull();
    expect(deckIndex('live', undefined)).toBeNull();
  });
});
