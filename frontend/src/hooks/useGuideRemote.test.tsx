import { act, renderHook, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { COMMAND_RETRY_DELAY_MS } from '@/constants/admin';
import { ADMIN_TEXTS } from '@/constants/adminTexts';
import { getScreenSession } from '@/services/screenService';
import { setPresentation } from '@/services/sessionService';
import { aProblem, aSessionOf, aSummary } from '@/test/adminBuilders';
import { adminWrapper, anAdminContext, aScope, deferred } from '@/test/renderAdmin';
import { aScreenSession } from '@/test/screenBuilders';
import type { AdminSessionSummaryDto, PresentationDto } from '@/types';

import { type GuideRemoteView, useGuideRemote } from './useGuideRemote';

vi.mock('@/services/sessionService', () => ({ setPresentation: vi.fn() }));
vi.mock('@/services/screenService', () => ({ getScreenSession: vi.fn() }));

const TEXTS = ADMIN_TEXTS.GUIDE_REMOTE;
const LIVE = aSummary(aSessionOf(5, { id: 's1' }));
const OTHER = aSummary(aSessionOf(5, { id: 's2', code: 'XYZ789' }));
const at = (slideIndex: number | null, version: number): PresentationDto => ({ slideIndex, version });
const served = (presentation?: PresentationDto) => aScreenSession('ACTIVE', presentation === undefined ? {} : { presentation });

/** What `sessions.live` answers now; a test changes it before it rerenders the hook. */
let live: AdminSessionSummaryDto | null;

beforeEach(() => {
  live = LIVE;
  vi.mocked(setPresentation).mockReset();
  vi.mocked(getScreenSession).mockReset();
  vi.mocked(getScreenSession).mockResolvedValue(served());
});

afterEach(() => {
  vi.useRealTimers();
});

/** Mounts the real hook under the admin and scope contexts; `index` is the phone's slide. */
function mount(index = 2, context = anAdminContext()) {
  const base = aScope().value;
  const scope = { ...base, sessions: { ...base.sessions, get live() { return live; } } };
  const onIndexChange = vi.fn();
  const hook = renderHook(({ at: slide }) => useGuideRemote(slide, onIndexChange), {
    initialProps: { at: index },
    wrapper: adminWrapper({ context, scope }),
  });
  return { ...hook, context, onIndexChange, move: (to: number) => { hook.rerender({ at: to }); } };
}

type Ready = Extract<GuideRemoteView, { kind: 'ready' }>;

/** The current view, which must be `ready`. */
function ready(view: GuideRemoteView): Ready {
  if (view.kind !== 'ready') throw new Error(`view is ${view.kind}`);
  return view;
}

/** Waits for the first read of the presentation. */
async function loaded(result: { current: { view: GuideRemoteView } }): Promise<void> {
  await waitFor(() => { expect(result.current.view.kind).not.toBe('loading'); });
}

/** Runs `fn` inside `act` and lets the promises it started settle. */
async function run(fn: () => void): Promise<void> {
  await act(async () => {
    fn();
    await Promise.resolve();
  });
}

/** Lets pending promises settle. */
async function settle(): Promise<void> {
  await run(() => undefined);
}

describe('useGuideRemote', () => {
  // Red when the phone follows by inequality: it sends `index` whenever it differs from the shown slide.
  it('F12 no live session gives none without a request; a live one is read; a slide of the projector is adopted, not pushed', async () => {
    live = null;
    const none = mount();
    expect(none.result.current.view).toEqual({ kind: 'none' });
    await settle();
    expect(getScreenSession).not.toHaveBeenCalled();
    none.unmount();

    live = LIVE;
    vi.mocked(getScreenSession).mockResolvedValue(served(at(5, 3)));
    const { result, onIndexChange, move } = mount(2);
    expect(result.current.view.kind).toBe('loading');
    await waitFor(() => { expect(result.current.view.kind).toBe('ready'); });
    expect(getScreenSession).toHaveBeenCalledWith('s1');
    expect(ready(result.current.view)).toMatchObject({ sessionCode: 'ABC234', on: true, status: TEXTS.ON, toggleLabel: TEXTS.TURN_OFF });
    expect(onIndexChange).toHaveBeenCalledTimes(1);
    expect(onIndexChange).toHaveBeenCalledWith(5);

    move(5);
    await settle();
    expect(onIndexChange).toHaveBeenCalledTimes(1);
    expect(setPresentation).not.toHaveBeenCalled();
  });

  // Red when the turn-on sends slide 0 instead of the phone's slide, or an index change while off is sent.
  it('F13 off to on sends the body with the phone slide, on to off sends a null slide, index changes while off send nothing', async () => {
    vi.mocked(getScreenSession).mockResolvedValue(served(at(null, 3)));
    vi.mocked(setPresentation).mockResolvedValueOnce(at(6, 4)).mockResolvedValueOnce(at(null, 5));
    const { result, move } = mount(2);
    await loaded(result);
    expect(ready(result.current.view)).toMatchObject({ on: false, status: TEXTS.OFF, toggleLabel: TEXTS.TURN_ON });

    move(6);
    await settle();
    expect(setPresentation).not.toHaveBeenCalled();

    await run(() => { ready(result.current.view).onToggle(); });
    expect(setPresentation).toHaveBeenCalledTimes(1);
    expect(setPresentation).toHaveBeenLastCalledWith('s1', { commandId: expect.any(String) as string, expectedStateVersion: 3, slideIndex: 6 });
    await waitFor(() => { expect(ready(result.current.view)).toMatchObject({ on: true, sending: false, toggleLabel: TEXTS.TURN_OFF }); });

    await run(() => { ready(result.current.view).onToggle(); });
    expect(setPresentation).toHaveBeenLastCalledWith('s1', { commandId: expect.any(String) as string, expectedStateVersion: 4, slideIndex: null });
    await waitFor(() => { expect(ready(result.current.view)).toMatchObject({ on: false, toggleLabel: TEXTS.TURN_ON }); });
    expect(setPresentation).toHaveBeenCalledTimes(2);
  });

  // Red when `confirmed` clears `wanted` or the single flight is dropped: the latest slide is lost or sent beside the first.
  it('F14 while on, one new index sends one command; two more changes in the flight give one more with the last index and the answered version', async () => {
    vi.mocked(getScreenSession).mockResolvedValue(served(at(2, 1)));
    const first = deferred<PresentationDto>();
    const second = deferred<PresentationDto>();
    vi.mocked(setPresentation).mockReturnValueOnce(first.promise).mockReturnValueOnce(second.promise);
    const { result, move } = mount(2);
    await loaded(result);

    move(3);
    await waitFor(() => { expect(setPresentation).toHaveBeenCalledTimes(1); });
    expect(setPresentation).toHaveBeenLastCalledWith('s1', { commandId: expect.any(String) as string, expectedStateVersion: 1, slideIndex: 3 });
    expect(ready(result.current.view)).toMatchObject({ sending: true, status: TEXTS.SENDING });

    move(4);
    move(5);
    await settle();
    expect(setPresentation).toHaveBeenCalledTimes(1);

    await run(() => { first.resolve(at(3, 2)); });
    await waitFor(() => { expect(setPresentation).toHaveBeenCalledTimes(2); });
    expect(setPresentation).toHaveBeenLastCalledWith('s1', { commandId: expect.any(String) as string, expectedStateVersion: 2, slideIndex: 5 });

    await run(() => { second.resolve(at(5, 3)); });
    await waitFor(() => { expect(ready(result.current.view).sending).toBe(false); });
    await settle();
    expect(setPresentation).toHaveBeenCalledTimes(2);
  });

  // Red when the resend gets a new id, the retry gets a new id, or a new index keeps the old one.
  it('F15 no answer: one resend after the delay with the same id; again none gives the error and a retry that reuses the id; a new index gets a new id', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    vi.mocked(getScreenSession).mockResolvedValue(served(at(2, 1)));
    vi.mocked(setPresentation).mockRejectedValue(new Error('Network Error'));
    const { result, move } = mount(2);
    await loaded(result);
    const ids = () => vi.mocked(setPresentation).mock.calls.map(([, body]) => body.commandId);

    move(3);
    await waitFor(() => { expect(setPresentation).toHaveBeenCalledTimes(1); });
    await act(async () => { await vi.advanceTimersByTimeAsync(COMMAND_RETRY_DELAY_MS / 2); });
    expect(setPresentation).toHaveBeenCalledTimes(1);
    await act(async () => { await vi.advanceTimersByTimeAsync(COMMAND_RETRY_DELAY_MS / 2); });
    expect(setPresentation).toHaveBeenCalledTimes(2);
    expect(vi.mocked(setPresentation).mock.calls[1]?.[1]).toEqual(vi.mocked(setPresentation).mock.calls[0]?.[1]);
    await waitFor(() => { expect(ready(result.current.view).error).toBe(ADMIN_TEXTS.PROBLEM.NETWORK); });
    expect(ready(result.current.view).onRetry).not.toBeNull();

    await run(() => { ready(result.current.view).onRetry?.(); });
    await act(async () => { await vi.advanceTimersByTimeAsync(COMMAND_RETRY_DELAY_MS); });
    expect(setPresentation).toHaveBeenCalledTimes(4);
    expect(new Set(ids()).size).toBe(1);
    await waitFor(() => { expect(ready(result.current.view).error).not.toBeNull(); });

    move(4);
    await waitFor(() => { expect(setPresentation).toHaveBeenCalledTimes(5); });
    expect(vi.mocked(setPresentation).mock.calls[4]?.[1]).toMatchObject({ slideIndex: 4 });
    expect(ids()[4]).not.toBe(ids()[0]);
    expect(ready(result.current.view).error).toBeNull();
  });

  // Red when the refused command is resent, the server's slide is not adopted or the notice is missing.
  it('F16 STATE_VERSION_CONFLICT reloads once, adopts the server slide, shows the conflict notice and sends nothing again', async () => {
    vi.mocked(getScreenSession).mockResolvedValueOnce(served(at(2, 1))).mockResolvedValueOnce(served(at(6, 4)));
    vi.mocked(setPresentation).mockRejectedValueOnce(aProblem('STATE_VERSION_CONFLICT', 409));
    const { result, move, onIndexChange } = mount(2);
    await loaded(result);

    move(3);
    await waitFor(() => { expect(ready(result.current.view).status).toBe(TEXTS.CONFLICT); });
    expect(getScreenSession).toHaveBeenCalledTimes(2);
    expect(onIndexChange).toHaveBeenCalledTimes(1);
    expect(onIndexChange).toHaveBeenCalledWith(6);
    expect(ready(result.current.view)).toMatchObject({ on: true, sending: false, error: null });
    await settle();
    expect(setPresentation).toHaveBeenCalledTimes(1);
  });

  // Red when SESSION_FINISHED is a plain error, the 401 does not sign out or the 429 loses its retry.
  it('F17 SESSION_FINISHED, SESSION_NOT_FOUND and FORBIDDEN give ended; 401 signs out; 429 gives the error with retry', async () => {
    vi.mocked(getScreenSession).mockResolvedValue(served(at(null, 1)));
    for (const [code, status] of [['SESSION_FINISHED', 409], ['SESSION_NOT_FOUND', 404], ['FORBIDDEN', 403]] as const) {
      vi.mocked(setPresentation).mockRejectedValueOnce(aProblem(code, status));
      const ended = mount(2);
      await loaded(ended.result);
      await run(() => { ready(ended.result.current.view).onToggle(); });
      await waitFor(() => { expect(ended.result.current.view).toEqual({ kind: 'ended' }); });
      ended.unmount();
    }

    vi.mocked(setPresentation).mockRejectedValueOnce(aProblem('UNAUTHENTICATED', 401));
    const out = mount(2);
    await loaded(out.result);
    await run(() => { ready(out.result.current.view).onToggle(); });
    await waitFor(() => { expect(out.context.dispatch).toHaveBeenCalledWith({ type: 'me/loaded', admin: null }); });
    expect(out.result.current.view.kind).toBe('ready');
    out.unmount();

    vi.mocked(setPresentation).mockRejectedValueOnce(aProblem('RATE_LIMITED', 429));
    const limited = mount(2);
    await loaded(limited.result);
    await run(() => { ready(limited.result.current.view).onToggle(); });
    await waitFor(() => { expect(ready(limited.result.current.view).error).toBe(ADMIN_TEXTS.PROBLEM.RATE_LIMITED(60)); });
    expect(ready(limited.result.current.view).onRetry).not.toBeNull();
  });

  // Red when the staleness check is dropped: a late answer then changes the view, signs out or reloads.
  it('F18 an answer that arrives after unmount or after the live session changed changes nothing', async () => {
    vi.mocked(getScreenSession).mockResolvedValue(served(at(null, 1)));
    const gone = deferred<PresentationDto>();
    vi.mocked(setPresentation).mockReturnValueOnce(gone.promise);
    const first = mount(2);
    await loaded(first.result);
    await run(() => { ready(first.result.current.view).onToggle(); });
    first.unmount();
    await run(() => { gone.reject(aProblem('STATE_VERSION_CONFLICT', 409)); });
    expect(getScreenSession).toHaveBeenCalledTimes(1);
    expect(first.context.dispatch).not.toHaveBeenCalled();

    vi.mocked(getScreenSession).mockClear();
    vi.mocked(setPresentation).mockClear();
    const lateCommand = deferred<PresentationDto>();
    vi.mocked(setPresentation).mockReturnValueOnce(lateCommand.promise);
    const second = mount(2);
    await loaded(second.result);
    await run(() => { ready(second.result.current.view).onToggle(); });
    live = OTHER;
    vi.mocked(getScreenSession).mockResolvedValue(served(at(null, 0)));
    second.rerender({ at: 2 });
    await waitFor(() => { expect(ready(second.result.current.view).sessionCode).toBe('XYZ789'); });
    await run(() => { lateCommand.resolve(at(2, 2)); });
    await settle();
    expect(ready(second.result.current.view)).toMatchObject({ sessionCode: 'XYZ789', on: false, sending: false });
    second.unmount();

    live = LIVE;
    const lateLoad = deferred<ReturnType<typeof served>>();
    vi.mocked(getScreenSession).mockReturnValueOnce(lateLoad.promise);
    const third = mount(2);
    live = OTHER;
    vi.mocked(getScreenSession).mockResolvedValue(served(at(null, 0)));
    third.rerender({ at: 2 });
    await waitFor(() => { expect(third.result.current.view.kind).toBe('ready'); });
    await run(() => { lateLoad.resolve(served(at(7, 9))); });
    await settle();
    expect(third.onIndexChange).not.toHaveBeenCalled();
    expect(ready(third.result.current.view)).toMatchObject({ sessionCode: 'XYZ789', on: false });
  });

  // Red when the 401 of the initial read is shown as a failed view instead of signing the teacher out.
  it('F29 a 401 on the initial read signs the teacher out; the view stays loading and nothing is sent', async () => {
    vi.mocked(getScreenSession).mockRejectedValue(aProblem('UNAUTHENTICATED', 401));
    const { result, context } = mount(2);

    await waitFor(() => { expect(context.dispatch).toHaveBeenCalledWith({ type: 'me/loaded', admin: null }); });
    expect(result.current.view.kind).toBe('loading');
    expect(setPresentation).not.toHaveBeenCalled();
  });
});
