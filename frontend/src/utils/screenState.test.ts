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

  // Red when the `presentation/changed` case returns the state unchanged.
  it('F01 presentation/changed with a higher version replaces the presentation, also when the snapshot had none', () => {
    const bare = { screen: aScreenSession('LOBBY'), leaderboard: null };
    expect(bare.screen.presentation).toBeUndefined();
    const first = screenBoardReducer(bare, { type: 'presentation/changed', presentation: { slideIndex: 2, version: 1 } });
    expect(first.screen?.presentation).toEqual({ slideIndex: 2, version: 1 });

    const second = screenBoardReducer(first, { type: 'presentation/changed', presentation: { slideIndex: 4, version: 2 } });
    expect(second.screen?.presentation).toEqual({ slideIndex: 4, version: 2 });
    expect(second.screen?.session).toBe(bare.screen.session);
  });

  // Red when the version comparison is removed (a late event would win over the snapshot) or the no-screen guard is.
  it('F02 presentation/changed with an equal or lower version is ignored, and so is one before the first snapshot', () => {
    const shown = { screen: aScreenSession('LOBBY', { presentation: { slideIndex: 3, version: 5 } }), leaderboard: null };
    expect(screenBoardReducer(shown, { type: 'presentation/changed', presentation: { slideIndex: 1, version: 5 } })).toBe(shown);
    expect(screenBoardReducer(shown, { type: 'presentation/changed', presentation: { slideIndex: null, version: 4 } })).toBe(shown);
    expect(screenBoardReducer(INITIAL_SCREEN_BOARD, { type: 'presentation/changed', presentation: { slideIndex: 1, version: 1 } })).toBe(INITIAL_SCREEN_BOARD);
  });

  // Red when `snapshot/loaded` keeps the held presentation or `session/changed` drops it.
  it('F03 session/changed keeps the held presentation; snapshot/loaded replaces it, also by off', () => {
    const shown = { screen: aScreenSession('LOBBY', { presentation: { slideIndex: 3, version: 5 } }), leaderboard: null };
    const changed = screenBoardReducer(shown, { type: 'session/changed', session: aSession(9) });
    expect(changed.screen?.presentation).toEqual({ slideIndex: 3, version: 5 });
    expect(changed.screen?.session.version).toBe(9);

    const off = aScreenSession('LOBBY', { presentation: { slideIndex: null, version: 6 } });
    expect(screenBoardReducer(shown, { type: 'snapshot/loaded', screen: off, leaderboard: null }).screen?.presentation).toEqual({ slideIndex: null, version: 6 });
    const absent = aScreenSession('LOBBY');
    expect(screenBoardReducer(shown, { type: 'snapshot/loaded', screen: absent, leaderboard: null }).screen?.presentation).toBeUndefined();
  });

  // Red when the `presentation.updated` branch of `screenEventAction` is removed.
  it('F04 screenEventAction maps presentation.updated to presentation/changed; other events as before', () => {
    const event = anEvent('presentation.updated', 6, { slideIndex: 7, version: 3 });
    expect(screenEventAction(event)).toEqual({ type: 'presentation/changed', presentation: { slideIndex: 7, version: 3 } });
    expect(screenEventAction(anEvent('session.paused', 6))?.type).toBe('session/changed');
    expect(screenEventAction(anEvent('leaderboard.updated', 6))?.type).toBe('leaderboard/changed');
    expect(screenEventAction(anEvent('participant.status', 6))).toBeNull();
  });
});
