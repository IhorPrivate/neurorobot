import { describe, expect, it } from 'vitest';

import { LOCK, PROBLEM_TEXTS } from '@/constants/playerTexts';
import { aPlayerSnapshot } from '@/test/playerBuilders';
import { aSession } from '@/test/uiKitBuilders';

import { ALL_DENIED, disabledReason, isPaused } from './playerGuards';

describe('playerGuards', () => {
  // Red when the permission text is returned before the lock reason (a paused pupil would read the wrong cause).
  it('T13 disabledReason: the lock reason first, then the problem text of a denied permission, null when allowed; denied with reason null gives LOCK.LOADING', () => {
    const open = { locked: false, reason: null };
    const paused = { locked: true, reason: LOCK.PAUSED };
    const denied = { allowed: false, reason: 'ATTEMPT_LIMIT_REACHED' } as const;

    expect(disabledReason(paused, denied)).toBe(LOCK.PAUSED);
    expect(disabledReason(paused, { allowed: true, reason: null })).toBe(LOCK.PAUSED);
    expect(disabledReason(open, denied)).toBe(PROBLEM_TEXTS.ATTEMPT_LIMIT_REACHED);
    expect(disabledReason(open, { allowed: true, reason: null })).toBeNull();
    expect(disabledReason(open, { allowed: false, reason: null })).toBe(LOCK.LOADING);
    expect(disabledReason({ locked: true, reason: null }, denied)).toBe(LOCK.LOADING);
    expect(Object.values(ALL_DENIED).every((p) => !p.allowed && p.reason === null)).toBe(true);
  });

  // Red when the session status is ignored: a FINISHED session would keep the pause overlay.
  it('T82 isPaused holds only for a paused ACTIVE session', () => {
    const snapshot = (status: 'ACTIVE' | 'FINISHED', paused: boolean) => aPlayerSnapshot({ session: { ...aSession(5), status, paused } });

    expect(isPaused(snapshot('ACTIVE', true))).toBe(true);
    expect(isPaused(snapshot('ACTIVE', false))).toBe(false);
    expect(isPaused(snapshot('FINISHED', true))).toBe(false);
    expect(isPaused(null)).toBe(false);
  });
});
