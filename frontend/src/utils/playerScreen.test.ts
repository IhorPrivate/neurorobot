import { describe, expect, it } from 'vitest';

import { aPlayerSnapshot, aStageProgress } from '@/test/playerBuilders';
import { aSession } from '@/test/uiKitBuilders';
import type { PlayerSnapshot, SessionSnapshot } from '@/types';

import { canCompleteStage, selectPlayerScreen } from './playerScreen';

/** A snapshot whose session is `session` and whose stage is `stage`. */
function at(session: Partial<SessionSnapshot>, stage: number, rest: Partial<PlayerSnapshot> = {}): PlayerSnapshot {
  return aPlayerSnapshot({ session: { ...aSession(5), ...session }, stage, ...rest });
}

describe('selectPlayerScreen', () => {
  // Red when CANCELLED is tested after LOBBY/stage 0: a session cancelled in the lobby would show the lobby.
  it('T12 selects the screen: no snapshot, LOBBY, stage 1 OPEN, stage 2 OPEN, stage WAITING, participant WAITING, FINISHED, CANCELLED, stage 3; paused only when ACTIVE and paused', () => {
    expect(selectPlayerScreen(null)).toEqual({ screen: 'lobby', paused: false });
    expect(selectPlayerScreen(at({ status: 'LOBBY' }, 0)).screen).toBe('lobby');
    expect(selectPlayerScreen(aPlayerSnapshot()).screen).toBe('architect');
    expect(selectPlayerScreen(at({}, 2, { stages: [aStageProgress(1, { status: 'CLOSED' }), aStageProgress(2, { status: 'OPEN' })] })).screen).toBe('trainer');
    expect(selectPlayerScreen(at({}, 1, { stages: [aStageProgress(1, { status: 'WAITING' }), aStageProgress(2)] })).screen).toBe('waiting');
    expect(selectPlayerScreen(at({}, 2, { stages: [aStageProgress(1, { status: 'CLOSED' }), aStageProgress(2, { status: 'CLOSED' })] })).screen).toBe('waiting');
    const waiting = aPlayerSnapshot();
    expect(selectPlayerScreen({ ...waiting, participant: { ...waiting.participant, status: 'WAITING' } }).screen).toBe('waiting');
    expect(selectPlayerScreen(at({ status: 'FINISHED' }, 3)).screen).toBe('final');
    expect(selectPlayerScreen(at({ status: 'CANCELLED' }, 0)).screen).toBe('final');
    expect(selectPlayerScreen(at({ status: 'CANCELLED' }, 1)).screen).toBe('final');
    expect(selectPlayerScreen(at({ status: 'ACTIVE' }, 3)).screen).toBe('final');
    expect(selectPlayerScreen(at({ status: 'ACTIVE' }, 7)).screen).toBe('lobby');

    expect(selectPlayerScreen(at({ paused: true }, 1)).paused).toBe(true);
    expect(selectPlayerScreen(at({ paused: true, status: 'LOBBY' }, 0)).paused).toBe(false);
    expect(selectPlayerScreen(at({ paused: true, status: 'FINISHED' }, 3)).paused).toBe(false);
    expect(selectPlayerScreen(at({ paused: false }, 1)).paused).toBe(false);
  });

  // Red when the `attemptsUsed >= 1` test is dropped: the control would show before the first attempt.
  it('T81 canCompleteStage holds only for an OPEN stage with at least one attempt and a participant not WAITING', () => {
    const attempted = aPlayerSnapshot({ stages: [aStageProgress(1, { attemptsUsed: 1 }), aStageProgress(2)] });
    expect(canCompleteStage(attempted)).toBe(true);
    expect(canCompleteStage(aPlayerSnapshot())).toBe(false);
    expect(canCompleteStage(null)).toBe(false);
    expect(canCompleteStage(at({}, 3))).toBe(false);
    expect(canCompleteStage({ ...attempted, stages: [aStageProgress(1, { attemptsUsed: 1, status: 'WAITING' }), aStageProgress(2)] })).toBe(false);
    expect(canCompleteStage({ ...attempted, participant: { ...attempted.participant, status: 'WAITING' } })).toBe(false);
  });
});
