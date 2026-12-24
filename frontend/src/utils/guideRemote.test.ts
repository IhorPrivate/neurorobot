import { describe, expect, it } from 'vitest';

import type { PresentationDto } from '@/types';

import { INITIAL_REMOTE, isStale, remoteReducer, type RemoteState, slideToSend } from './guideRemote';

const at = (slideIndex: number | null, version: number): PresentationDto => ({ slideIndex, version });

/** A loaded remote at the given presentation; `rest` changes the other fields. */
const held = (presentation: PresentationDto, rest: Partial<RemoteState> = {}): RemoteState => ({ ...INITIAL_REMOTE, presentation, ...rest });

describe('remoteReducer', () => {
  // Red when `loaded` or `confirmed` with a lower version is applied, `loaded` keeps `wanted`, or `moved` keeps the conflict notice.
  it('F10 loaded clears wanted, moved sets wanted and clears failed and an old conflict notice, confirmed replaces, failed, retry, ended and reset; lower versions are ignored', () => {
    const loaded = remoteReducer(INITIAL_REMOTE, { type: 'loaded', presentation: at(2, 4) });
    expect(loaded).toEqual({ ...INITIAL_REMOTE, presentation: at(2, 4) });
    expect(remoteReducer(loaded, { type: 'loaded', presentation: at(null, 4) }).presentation).toEqual(at(null, 4));
    expect(remoteReducer(loaded, { type: 'loaded', presentation: at(1, 3) })).toBe(loaded);
    expect(remoteReducer(held(at(2, 4), { wanted: 6 }), { type: 'loaded', presentation: at(5, 7) })).toMatchObject({ presentation: at(5, 7), wanted: null });
    expect(remoteReducer(loaded, { type: 'loaded', presentation: at(3, 5), conflict: true }).conflict).toBe(true);

    expect(remoteReducer(INITIAL_REMOTE, { type: 'moved', index: 3 })).toBe(INITIAL_REMOTE);
    const failedState = held(at(2, 4), { failed: { slideIndex: 3, problem: new Error('x') } });
    expect(remoteReducer(failedState, { type: 'moved', index: 6 })).toMatchObject({ wanted: 6, failed: null });
    expect(remoteReducer(held(at(null, 4), { conflict: true }), { type: 'moved', index: 6 }).conflict).toBe(false);

    const sending = remoteReducer(held(at(2, 4), { wanted: 6 }), { type: 'sending' });
    expect(sending.sending).toBe(true);
    const confirmed = remoteReducer(sending, { type: 'confirmed', presentation: at(6, 5) });
    expect(confirmed).toMatchObject({ presentation: at(6, 5), sending: false, wanted: 6, failed: null });
    expect(remoteReducer(confirmed, { type: 'confirmed', presentation: at(1, 4) }).presentation).toEqual(at(6, 5));

    const problem = new Error('boom');
    expect(remoteReducer(sending, { type: 'failed', slideIndex: 6, problem })).toMatchObject({ sending: false, failed: { slideIndex: 6, problem } });
    expect(remoteReducer(failedState, { type: 'retry' }).failed).toBeNull();
    expect(remoteReducer(sending, { type: 'ended' })).toMatchObject({ ended: true, sending: false });
    expect(remoteReducer(confirmed, { type: 'reset' })).toBe(INITIAL_REMOTE);
  });

  // Red when `loaded` keeps `sending` or `failed`, so the page stays locked after a conflict.
  it('F25 loaded also ends sending and clears failed and the conflict of the earlier load', () => {
    const busy = held(at(2, 4), { sending: true, failed: { slideIndex: 3, problem: new Error('x') }, conflict: true });

    expect(remoteReducer(busy, { type: 'loaded', presentation: at(5, 5), conflict: true })).toMatchObject({ sending: false, failed: null, conflict: true });
    expect(remoteReducer(busy, { type: 'loaded', presentation: at(5, 5) })).toMatchObject({ sending: false, failed: null, conflict: false });
  });

  // Red when the lower-version `confirmed` returns the state as it is, so `sending` never ends.
  it('F26 confirmed with a lower version keeps the held presentation but ends sending', () => {
    const busy = held(at(6, 5), { sending: true, wanted: 7 });

    const next = remoteReducer(busy, { type: 'confirmed', presentation: at(1, 4) });

    expect(next).toEqual({ ...busy, sending: false });
    const idle = held(at(6, 5));
    expect(remoteReducer(idle, { type: 'confirmed', presentation: at(1, 4) })).toBe(idle);
  });

  // Red when `sending` keeps `failed` or the conflict notice.
  it('F27 sending sets sending and clears failed and the conflict notice', () => {
    const state = held(at(2, 4), { conflict: true, failed: { slideIndex: 3, problem: new Error('x') } });

    expect(remoteReducer(state, { type: 'sending' })).toMatchObject({ sending: true, failed: null, conflict: false });
  });
});

describe('remoteReducer toggling, loadFailed and isStale', () => {
  const problem = new Error('x');
  const busy = (rest: Partial<RemoteState> = {}) => held(at(2, 4), { sending: true, toggling: true, ...rest });

  // Red when `sending` always sets `toggling` (or never), an ending action keeps it, or `isStale` asks which command failed.
  it('F31 sending sets toggling only for a toggle; every ending action clears it; loadFailed stores the problem and loaded or reset clear it; isStale needs an on presentation, a failed command and a wanted slide that is not shown', () => {
    const base = held(at(2, 4));
    expect(remoteReducer(base, { type: 'sending', toggle: true })).toMatchObject({ sending: true, toggling: true });
    expect(remoteReducer(base, { type: 'sending' })).toMatchObject({ sending: true, toggling: false });
    expect(remoteReducer(busy(), { type: 'sending', toggle: false })).toMatchObject({ sending: true, toggling: false });

    expect(remoteReducer(busy(), { type: 'confirmed', presentation: at(3, 5) })).toMatchObject({ sending: false, toggling: false });
    expect(remoteReducer(busy(), { type: 'confirmed', presentation: at(3, 1) })).toMatchObject({ sending: false, toggling: false });
    expect(remoteReducer(busy(), { type: 'failed', slideIndex: 3, problem })).toMatchObject({ sending: false, toggling: false });
    expect(remoteReducer(busy(), { type: 'ended' })).toMatchObject({ sending: false, toggling: false });
    expect(remoteReducer(busy(), { type: 'loaded', presentation: at(3, 5) })).toMatchObject({ sending: false, toggling: false });
    expect(remoteReducer(busy(), { type: 'loadFailed', problem })).toMatchObject({ sending: false, toggling: false, loadFailed: { problem } });

    const failedRead = remoteReducer(INITIAL_REMOTE, { type: 'loadFailed', problem });
    expect(failedRead.loadFailed).toEqual({ problem });
    expect(remoteReducer(failedRead, { type: 'loaded', presentation: at(null, 1) }).loadFailed).toBeNull();
    expect(remoteReducer(failedRead, { type: 'reset' })).toBe(INITIAL_REMOTE);

    expect(isStale(held(at(2, 4), { wanted: 3, failed: { slideIndex: 3, problem } }))).toBe(true);
    expect(isStale(held(at(2, 4), { wanted: 3, failed: { slideIndex: null, problem } }))).toBe(true);
    expect(isStale(held(at(2, 4), { wanted: 2, failed: { slideIndex: null, problem } }))).toBe(false);
    expect(isStale(held(at(2, 4), { failed: { slideIndex: null, problem } }))).toBe(false);
    expect(isStale(held(at(null, 4), { wanted: 3, failed: { slideIndex: 3, problem } }))).toBe(false);
    expect(isStale(held(at(2, 4), { wanted: 3 }))).toBe(false);
    expect(isStale(INITIAL_REMOTE)).toBe(false);
  });
});

describe('slideToSend', () => {
  const ready = held(at(2, 4), { wanted: 5 });

  // Red when `sending` (or any other guard) is ignored: a second command would go out beside the first.
  it('F11 gives wanted when on and different from the shown slide; nothing when off, sending, failed, ended, not loaded, equal or not moved', () => {
    expect(slideToSend(ready)).toBe(5);
    expect(slideToSend(held(at(2, 4), { wanted: 0 }))).toBe(0);

    expect(slideToSend(held(at(null, 4), { wanted: 5 }))).toBeUndefined();
    expect(slideToSend({ ...ready, sending: true })).toBeUndefined();
    expect(slideToSend({ ...ready, failed: { slideIndex: 5, problem: new Error('x') } })).toBeUndefined();
    expect(slideToSend({ ...ready, ended: true })).toBeUndefined();
    expect(slideToSend({ ...INITIAL_REMOTE, wanted: 5 })).toBeUndefined();
    expect(slideToSend(held(at(5, 4), { wanted: 5 }))).toBeUndefined();
    expect(slideToSend(held(at(2, 4)))).toBeUndefined();
  });
});
