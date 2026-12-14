import { describe, expect, it } from 'vitest';

import { aBoard, anEvent, aSession } from '@/test/uiKitBuilders';
import { aScreenSession } from '@/test/screenBuilders';

import { INITIAL_SCREEN_BOARD, screenBoardReducer, screenEventAction } from './screenState';

const held = { screen: aScreenSession('ACTIVE', { session: { version: 5 } }), leaderboard: aBoard({ version: 3 }) };

describe('screenState', () => {
  // Red when a failed (null) board replaces the held one.
  it('T09 snapshot/loaded replaces both; a null board keeps the held one', () => {
    const screen = aScreenSession('ACTIVE', { session: { version: 6 } });
    const next = aBoard({ version: 4 });
    expect(screenBoardReducer(held, { type: 'snapshot/loaded', screen, leaderboard: next })).toEqual({ screen, leaderboard: next });
    expect(screenBoardReducer(held, { type: 'snapshot/loaded', screen, leaderboard: null })).toEqual({ screen, leaderboard: held.leaderboard });
  });

  // Red when the version check is dropped.
  it('T10 session/changed ignores an older version and replaces on equal or newer', () => {
    const paused = (version: number) => ({ ...aSession(version), paused: true, pauseMessage: 'm' });
    expect(screenBoardReducer(held, { type: 'session/changed', session: paused(4) })).toBe(held);
    expect(screenBoardReducer(held, { type: 'session/changed', session: paused(5) }).screen?.session).toMatchObject({ paused: true, pauseMessage: 'm' });
    expect(screenBoardReducer(held, { type: 'session/changed', session: paused(7) }).screen?.session.version).toBe(7);
    const state = screenBoardReducer(INITIAL_SCREEN_BOARD, { type: 'session/changed', session: paused(9) });
    expect(state).toBe(INITIAL_SCREEN_BOARD);
  });

  // Red when only held + 1 is applied.
  it('T11 leaderboard/changed applies only a newer version', () => {
    const at = (version: number) => aBoard({ version });
    expect(screenBoardReducer(held, { type: 'leaderboard/changed', leaderboard: at(3) })).toBe(held);
    expect(screenBoardReducer(held, { type: 'leaderboard/changed', leaderboard: at(2) })).toBe(held);
    expect(screenBoardReducer(held, { type: 'leaderboard/changed', leaderboard: at(4) }).leaderboard?.version).toBe(4);
    expect(screenBoardReducer(held, { type: 'leaderboard/changed', leaderboard: at(6) }).leaderboard?.version).toBe(6);
    expect(screenBoardReducer({ screen: held.screen, leaderboard: null }, { type: 'leaderboard/changed', leaderboard: at(1) }).leaderboard?.version).toBe(1);
  });

  // Red when participant.status (private data) is mapped to an action.
  it('T12 screenEventAction maps session.* and leaderboard.updated only', () => {
    for (const type of ['session.updated', 'session.paused', 'session.resumed', 'session.finished'] as const) {
      const event = anEvent(type, 6);
      expect(screenEventAction(event)).toEqual({ type: 'session/changed', session: event.data.session });
    }
    const board = anEvent('leaderboard.updated', 6, aBoard({ version: 9 }));
    expect(screenEventAction(board)).toEqual({ type: 'leaderboard/changed', leaderboard: board.data });
    expect(screenEventAction(anEvent('participant.status', 6))).toBeNull();
    expect(screenEventAction(anEvent('model.updated', 6))).toBeNull();
  });
});
