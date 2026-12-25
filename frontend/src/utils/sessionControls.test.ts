import { describe, expect, it } from 'vitest';

import { ADMIN_TEXTS } from '@/constants/adminTexts';
import { aSessionOf } from '@/test/adminBuilders';

import { type ControlKind, controlStates } from './sessionControls';

const KINDS: ControlKind[] = ['start', 'pause', 'resume', 'unlock', 'finish', 'cancel', 'rotate'];
const enabledOf = (states: ReturnType<typeof controlStates>): ControlKind[] => KINDS.filter((k) => states[k].enabled);

describe('controlStates', () => {
  // Red when unlock is off again at stage 2 (or any cell of the matrix changes).
  it.each([
    ['LOBBY', { status: 'LOBBY', stage: 0 }, ['start', 'cancel', 'rotate']],
    ['STAGE_1', { status: 'ACTIVE', stage: 1 }, ['pause', 'unlock', 'finish', 'cancel', 'rotate']],
    ['STAGE_1_PAUSED', { status: 'ACTIVE', stage: 1, paused: true }, ['resume', 'unlock', 'finish', 'cancel', 'rotate']],
    ['STAGE_2', { status: 'ACTIVE', stage: 2 }, ['pause', 'unlock', 'finish', 'cancel', 'rotate']],
    ['STAGE_2_PAUSED', { status: 'ACTIVE', stage: 2, paused: true }, ['resume', 'unlock', 'finish', 'cancel', 'rotate']],
    ['FINISHED', { status: 'FINISHED', stage: 3 }, []],
    ['CANCELLED', { status: 'CANCELLED', stage: 1 }, []],
  ] as const)('T14 %s enables exactly the commands of the matrix', (_name, fields, enabled) => {
    const states = controlStates(aSessionOf(1, { ...fields }), 'online', false);

    expect(enabledOf(states)).toEqual(enabled);
    KINDS.filter((k) => !enabled.includes(k as never)).forEach((k) => {
      expect(states[k].reason).not.toBeNull();
    });
  });

  it('T14b names the reason: lobby, active, pause, stage, live', () => {
    const lobby = controlStates(aSessionOf(1, { status: 'LOBBY' }), 'online', false);
    expect(lobby.pause.reason).toBe(ADMIN_TEXTS.CONTROLS.ONLY_ACTIVE);
    const paused = controlStates(aSessionOf(1, { paused: true }), 'online', false);
    expect(paused.pause.reason).toBe(ADMIN_TEXTS.CONTROLS.ALREADY_PAUSED);
    const running = controlStates(aSessionOf(1, { stage: 2 }), 'online', false);
    expect(running.resume.reason).toBe(ADMIN_TEXTS.CONTROLS.NOT_PAUSED);
    expect(running.start.reason).toBe(ADMIN_TEXTS.CONTROLS.ONLY_LOBBY);
    expect(controlStates(aSessionOf(1, { status: 'FINISHED' }), 'online', false).cancel.reason).toBe(ADMIN_TEXTS.CONTROLS.ONLY_LIVE);
    expect(controlStates(aSessionOf(1, { status: 'FINISHED' }), 'online', false).finish.reason).toBe(ADMIN_TEXTS.CONTROLS.ONLY_ACTIVE);
    expect(controlStates(aSessionOf(1, { status: 'FINISHED' }), 'online', false).unlock.reason).toBe(ADMIN_TEXTS.CONTROLS.ONLY_ACTIVE);
  });

  // Red when unlock depends on the stage number again (`session.stage === 1 ? null : ...`).
  it('U01 unlock is enabled at ACTIVE stage 2 and 5, paused or not; LOBBY, FINISHED and CANCELLED give ONLY_ACTIVE', () => {
    for (const stage of [2, 5]) {
      for (const paused of [false, true]) {
        expect(controlStates(aSessionOf(1, { stage, paused }), 'online', false).unlock).toEqual({ enabled: true, reason: null });
      }
    }
    for (const status of ['LOBBY', 'FINISHED', 'CANCELLED'] as const) {
      expect(controlStates(aSessionOf(1, { status }), 'online', false).unlock).toEqual({ enabled: false, reason: ADMIN_TEXTS.CONTROLS.ONLY_ACTIVE });
    }
  });

  // Red when a lost connection or a running command leaves a button enabled.
  it.each(['connecting', 'reconnecting', 'offline'] as const)('T14c %s disables all with the offline reason; pending with the pending reason', (status) => {
    const session = aSessionOf(1);
    expect(enabledOf(controlStates(session, status, false))).toEqual([]);
    expect(controlStates(session, status, false).pause.reason).toBe(ADMIN_TEXTS.CONTROLS.OFFLINE);
    expect(enabledOf(controlStates(session, 'online', true))).toEqual([]);
    expect(controlStates(session, status, true).pause.reason).toBe(ADMIN_TEXTS.CONTROLS.PENDING);
    expect(enabledOf(controlStates(session, 'idle', false)).length).toBeGreaterThan(0);
  });
});
