import { describe, expect, it } from 'vitest';

import { STAGE_TITLES } from '@/constants/playerTexts';
import { aLevelsSnapshot } from '@/test/levelsFixtures';
import { aPlayerSnapshot, aStageProgress } from '@/test/playerBuilders';
import { aSession } from '@/test/uiKitBuilders';
import type { PlayerSnapshot, SessionSnapshot } from '@/types';

import { canCompleteStage, selectPlayerScreen, stageTitle } from './playerScreen';

/** A snapshot whose session is `session` and whose stage is `stage`. */
function at(session: Partial<SessionSnapshot>, stage: number, rest: Partial<PlayerSnapshot> = {}): PlayerSnapshot {
  return aPlayerSnapshot({ session: { ...aSession(5), ...session }, stage, ...rest });
}

describe('selectPlayerScreen', () => {
  // Red when CANCELLED is tested after LOBBY/stage 0: a session cancelled in the lobby would show the lobby.
  it('T12 selects the screen: no snapshot, LOBBY, stage 1 OPEN, stage 2 OPEN, stage WAITING, participant WAITING, FINISHED, CANCELLED; paused only when ACTIVE and paused', () => {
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
    expect(selectPlayerScreen(at({ status: 'ACTIVE' }, 3)).screen).toBe('lobby');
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

describe('five levels', () => {
  // Red when `|| stage === 3` returns to the final test: ACTIVE at level 3 would show the final view.
  it('U01 selectPlayerScreen: ACTIVE at stage 3, 4, 5 with an OPEN row is trainer, with a WAITING row waiting; FINISHED at stage 2, 3, 4, 6 is final; ACTIVE at stage 3 in a world of two stage rows is lobby', () => {
    for (const stageNo of [3, 4, 5]) {
      const snapshot = aLevelsSnapshot(stageNo);
      expect(selectPlayerScreen(snapshot).screen, String(stageNo)).toBe('trainer');
      const stages = snapshot.stages.map((row) => (row.stageNo === stageNo ? { ...row, status: 'WAITING' as const } : row));
      expect(selectPlayerScreen({ ...snapshot, stages }).screen, String(stageNo)).toBe('waiting');
    }
    for (const stageNo of [2, 3, 4, 6]) {
      expect(selectPlayerScreen(at({ status: 'FINISHED', stage: stageNo }, stageNo)).screen, String(stageNo)).toBe('final');
    }
    expect(selectPlayerScreen(at({}, 3, { stages: [aStageProgress(1, { status: 'CLOSED' }), aStageProgress(2, { status: 'CLOSED' })] })).screen).toBe('lobby');
  });

  // Red when the stage test of 1 and 2 returns to `canCompleteStage`: no "I finished the level" at level 4.
  it('U02 canCompleteStage is true at stage 4 (OPEN, one attempt) and false at stage 6 of a finished session and at stage 0', () => {
    const open = aLevelsSnapshot(4);
    const stages = open.stages.map((row) => (row.stageNo === 4 ? { ...row, attemptsUsed: 1 } : row));
    expect(canCompleteStage({ ...open, stages })).toBe(true);
    expect(canCompleteStage({ ...open, stages, stage: 6, session: { ...open.session, status: 'FINISHED', stage: 6 } })).toBe(false);
    expect(canCompleteStage({ ...open, stages, stage: 0 })).toBe(false);
  });

  // Red when every number gives the first name.
  it("U03 stageTitle(n) equals STAGE_TITLES[n] for 1 to 5 and is '' for 0, 6 and 7", () => {
    expect([1, 2, 3, 4, 5].map(stageTitle)).toEqual([1, 2, 3, 4, 5].map((n) => STAGE_TITLES[n as 1]));
    expect([0, 6, 7].map(stageTitle)).toEqual(['', '', '']);
  });
});
