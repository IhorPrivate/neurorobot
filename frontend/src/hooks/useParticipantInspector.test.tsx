import { act, renderHook, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';

import { inspectAttemptReplay, inspectAttempts, inspectModel, inspectModelVersions } from '@/services/inspectorService';
import { aFinished, aModel, anAttempt, aProblem, aReplay, aVersion, participantIdOf } from '@/test/adminBuilders';
import { adminWrapper, anAdminContext, aScope, deferred } from '@/test/renderAdmin';
import { aState, aStep, anEvent } from '@/test/uiKitBuilders';

import { initialInspector, inspectorProblem, inspectorReducer, useParticipantInspector } from './useParticipantInspector';

vi.mock('@/services/inspectorService', () => ({
  inspectModel: vi.fn(),
  inspectModelVersions: vi.fn(),
  inspectAttempts: vi.fn(),
  inspectAttemptReplay: vi.fn(),
}));

const P1 = participantIdOf('Anna');
const P2 = participantIdOf('Boris');

const answers = (attempts = [anAttempt('a1')]) => {
  vi.mocked(inspectModel).mockResolvedValue(aModel());
  vi.mocked(inspectModelVersions).mockResolvedValue({ items: [aVersion('model-1', 1, { current: true })] });
  vi.mocked(inspectAttempts).mockResolvedValue({ items: attempts });
};

const mount = (sessionId = 's1', participantId = P1) => {
  const scope = aScope();
  const context = anAdminContext();
  const hook = renderHook((props: { s: string; p: string }) => useParticipantInspector(props.s, props.p), {
    initialProps: { s: sessionId, p: participantId },
    wrapper: adminWrapper({ scope: scope.value, context }),
  });
  return { ...hook, scope, context };
};

const step = (n: number) => aStep({ stepNo: n, state: aState({ y: 4 - n }, n) });
const stepEvent = (participantId: string, attemptId: string, n: number) => anEvent('attempt.step', 10 + n, { participantId, attemptId, step: step(n) });

describe('useParticipantInspector loads', () => {
  // Red when the load runs with an empty session id.
  it('T31 loads model, versions and attempts for the pair; an empty session id makes no call', async () => {
    answers();
    const { result } = mount();
    expect(result.current.loading).toBe(true);
    await waitFor(() => { expect(result.current.loading).toBe(false); });
    expect(result.current.model?.id).toBe('model-1');
    expect(result.current.versions).toHaveLength(1);
    expect(result.current.attempts).toHaveLength(1);
    expect(inspectModel).toHaveBeenCalledWith('s1', P1);

    vi.mocked(inspectModel).mockClear();
    const idle = mount('');
    expect(idle.result.current.loading).toBe(false);
    act(() => { idle.result.current.openReplay('a1'); });
    expect(inspectModel).not.toHaveBeenCalled();
    expect(inspectAttemptReplay).not.toHaveBeenCalled();
  });

  it('T31b a 404 is stored as the error; a 401 also signs the teacher out; a network error becomes status 0', async () => {
    vi.mocked(inspectModel).mockRejectedValue(aProblem('PARTICIPANT_NOT_FOUND', 404));
    vi.mocked(inspectModelVersions).mockResolvedValue({ items: [] });
    vi.mocked(inspectAttempts).mockResolvedValue({ items: [] });
    const missing = mount();
    await waitFor(() => { expect(missing.result.current.error?.status).toBe(404); });
    expect(missing.result.current.loading).toBe(false);

    vi.mocked(inspectModel).mockRejectedValue(aProblem('UNAUTHENTICATED', 401));
    const out = mount();
    await waitFor(() => { expect(out.context.dispatch).toHaveBeenCalledWith({ type: 'me/loaded', admin: null }); });

    vi.mocked(inspectModel).mockRejectedValue(new Error('Network Error'));
    const dead = mount();
    await waitFor(() => { expect(dead.result.current.error?.status).toBe(0); });
    expect(inspectorProblem(new Error('x')).status).toBe(0);
  });

  it('T31c a RUNNING attempt in the list seeds liveSteps from its replay', async () => {
    answers([anAttempt('run', { status: 'RUNNING', endReason: null })]);
    vi.mocked(inspectAttemptReplay).mockResolvedValue(aReplay(anAttempt('run')));
    const { result } = mount();
    await waitFor(() => { expect(result.current.liveSteps).toHaveLength(2); });
    expect(inspectAttemptReplay).toHaveBeenCalledWith('s1', P1, 'run');
  });
});

describe('useParticipantInspector live', () => {
  // Red when the participant filter of `attempt.step` is dropped.
  it('T32 openReplay loads the replay; attempt.step of this participant appends, another is ignored; a new attemptId resets', async () => {
    answers();
    const { result, scope } = mount();
    await waitFor(() => { expect(result.current.loading).toBe(false); });

    vi.mocked(inspectAttemptReplay).mockResolvedValueOnce(aReplay(anAttempt('a1')));
    act(() => { result.current.openReplay('a1'); });
    await waitFor(() => { expect(result.current.replay?.attempt.id).toBe('a1'); });

    act(() => { scope.emit({ kind: 'event', event: stepEvent(P1, 'x', 1) }); });
    act(() => { scope.emit({ kind: 'event', event: stepEvent(P1, 'x', 2) }); });
    act(() => { scope.emit({ kind: 'event', event: stepEvent(P2, 'x', 3) }); });
    expect(result.current.liveSteps.map((s) => s.stepNo)).toEqual([1, 2]);
    act(() => { scope.emit({ kind: 'event', event: stepEvent(P1, 'y', 1) }); });
    expect(result.current.liveSteps.map((s) => s.stepNo)).toEqual([1]);
  });

  it('T32b attempt.finished reloads the attempts and clears the live attempt; another participant\'s is ignored', async () => {
    answers();
    const { result, scope } = mount();
    await waitFor(() => { expect(result.current.loading).toBe(false); });
    act(() => { scope.emit({ kind: 'event', event: stepEvent(P1, 'x', 1) }); });
    expect(result.current.liveSteps).toHaveLength(1);

    vi.mocked(inspectAttempts).mockClear();
    act(() => { scope.emit({ kind: 'event', event: aFinished(20, 'Boris') }); });
    expect(inspectAttempts).not.toHaveBeenCalled();
    expect(result.current.liveSteps).toHaveLength(1);

    vi.mocked(inspectAttempts).mockResolvedValue({ items: [anAttempt('a1'), anAttempt('a2', { attemptNo: 2 })] });
    act(() => { scope.emit({ kind: 'event', event: aFinished(21, 'Anna') }); });
    await waitFor(() => { expect(result.current.attempts).toHaveLength(2); });
    expect(result.current.liveSteps).toEqual([]);
  });

  it('T32c model.updated of this participant reloads model and versions; a loaded signal reloads all', async () => {
    answers();
    const { result, scope } = mount();
    await waitFor(() => { expect(result.current.loading).toBe(false); });

    vi.mocked(inspectModel).mockClear();
    vi.mocked(inspectAttempts).mockClear();
    act(() => { scope.emit({ kind: 'event', event: anEvent('model.updated', 30, { participantId: P2 }) }); });
    expect(inspectModel).not.toHaveBeenCalled();
    vi.mocked(inspectModel).mockResolvedValue(aModel({ id: 'model-2', revision: 2 }));
    act(() => { scope.emit({ kind: 'event', event: anEvent('model.updated', 31, { participantId: P1 }) }); });
    await waitFor(() => { expect(result.current.model?.id).toBe('model-2'); });
    expect(inspectAttempts).not.toHaveBeenCalled();

    act(() => { scope.emit({ kind: 'event', event: anEvent('session.paused', 32) }); });
    act(() => { scope.emit({ kind: 'loaded' }); });
    await waitFor(() => { expect(inspectAttempts).toHaveBeenCalledTimes(1); });
  });

  // Red when `stepGap` is ignored.
  it('T33 a stepGap of the live attempt replaces liveSteps with the replay\'s steps; one of a foreign attempt does nothing', async () => {
    answers();
    const { result, scope } = mount();
    await waitFor(() => { expect(result.current.loading).toBe(false); });
    act(() => { scope.emit({ kind: 'event', event: stepEvent(P1, 'live', 1) }); });
    await waitFor(() => { expect(result.current.liveSteps).toHaveLength(1); });

    vi.mocked(inspectAttemptReplay).mockClear();
    act(() => { scope.emit({ kind: 'stepGap', attemptId: 'foreign' }); });
    expect(inspectAttemptReplay).not.toHaveBeenCalled();

    vi.mocked(inspectAttemptReplay).mockResolvedValueOnce(aReplay(anAttempt('live')));
    act(() => { scope.emit({ kind: 'stepGap', attemptId: 'live' }); });
    await waitFor(() => { expect(result.current.liveSteps.map((s) => s.stepNo)).toEqual([1, 2]); });
  });

  it('T33b a stepGap of a RUNNING attempt of the list loads it; a replay failure is stored', async () => {
    answers([anAttempt('run', { status: 'RUNNING', endReason: null })]);
    vi.mocked(inspectAttemptReplay).mockRejectedValueOnce(aProblem('INTERNAL_ERROR', 500));
    const { result } = mount();
    await waitFor(() => { expect(result.current.error?.status).toBe(500); });
  });

  // Red when an answer of the previous participant is applied after the page moved on.
  it('T33c an answer arriving after the participant changed is dropped, also for a replay', async () => {
    const late = deferred<ReturnType<typeof aModel>>();
    vi.mocked(inspectModel).mockReturnValueOnce(late.promise);
    vi.mocked(inspectModelVersions).mockResolvedValue({ items: [] });
    vi.mocked(inspectAttempts).mockResolvedValue({ items: [] });
    const { result, rerender } = mount();
    vi.mocked(inspectModel).mockResolvedValue(aModel({ id: 'for-boris' }));
    rerender({ s: 's1', p: P2 });
    await waitFor(() => { expect(result.current.model?.id).toBe('for-boris'); });
    late.resolve(aModel({ id: 'for-anna' }));
    await act(async () => { await Promise.resolve(); });
    expect(result.current.model?.id).toBe('for-boris');

    const slow = deferred<ReturnType<typeof aReplay>>();
    vi.mocked(inspectAttemptReplay).mockReturnValueOnce(slow.promise);
    act(() => { result.current.openReplay('a1'); });
    rerender({ s: 's1', p: P1 });
    slow.resolve(aReplay());
    await act(async () => { await Promise.resolve(); });
    expect(result.current.replay).toBeNull();
  });

  it('T33d openReplay: a 404 is ignored, a 401 signs out, another failure is stored; the newest request wins', async () => {
    answers();
    const { result, context } = mount();
    await waitFor(() => { expect(result.current.loading).toBe(false); });

    vi.mocked(inspectAttemptReplay).mockRejectedValueOnce(aProblem('ATTEMPT_NOT_FOUND', 404));
    act(() => { result.current.openReplay('gone'); });
    await act(async () => { await Promise.resolve(); });
    expect(result.current.error).toBeNull();

    vi.mocked(inspectAttemptReplay).mockRejectedValueOnce(aProblem('UNAUTHENTICATED', 401));
    act(() => { result.current.openReplay('a1'); });
    await waitFor(() => { expect(context.dispatch).toHaveBeenCalledWith({ type: 'me/loaded', admin: null }); });

    vi.mocked(inspectAttemptReplay).mockRejectedValueOnce(new Error('Network Error'));
    act(() => { result.current.openReplay('a1'); });
    await waitFor(() => { expect(result.current.error?.status).toBe(0); });

    const first = deferred<ReturnType<typeof aReplay>>();
    vi.mocked(inspectAttemptReplay).mockReturnValueOnce(first.promise).mockResolvedValueOnce(aReplay(anAttempt('second')));
    act(() => { result.current.openReplay('first'); });
    act(() => { result.current.openReplay('second'); });
    await waitFor(() => { expect(result.current.replay?.attempt.id).toBe('second'); });
    first.resolve(aReplay(anAttempt('first')));
    await act(async () => { await Promise.resolve(); });
    expect(result.current.replay?.attempt.id).toBe('second');
  });
});

describe('inspectorReducer', () => {
  it('T32d an action of another scope starts from the empty state; live merges by step number; liveEnded, loaded and failed', () => {
    const base = initialInspector('a/b', true);
    const other = inspectorReducer(base, { scope: 'c/d', type: 'loaded' });
    expect(other).toMatchObject({ scope: 'c/d', loading: false });

    const one = inspectorReducer(base, { scope: 'a/b', type: 'live', attemptId: 'x', steps: [step(2), step(1)] });
    expect(one.liveSteps.map((s) => s.stepNo)).toEqual([1, 2]);
    const same = inspectorReducer(one, { scope: 'a/b', type: 'live', attemptId: 'x', steps: [step(3)] });
    expect(same.liveSteps).toHaveLength(3);
    const changed = inspectorReducer(one, { scope: 'a/b', type: 'live', attemptId: 'y', steps: [step(1)] });
    expect(changed.liveSteps).toHaveLength(1);
    const ended = inspectorReducer(same, { scope: 'a/b', type: 'liveEnded' });
    expect(ended).toMatchObject({ liveAttemptId: null, liveSteps: [] });
    const failed = inspectorReducer(base, { scope: 'a/b', type: 'failed', error: aProblem('INTERNAL_ERROR', 500) });
    expect(failed).toMatchObject({ loading: false });
    expect(failed.error?.status).toBe(500);
    expect(inspectorReducer(base, { scope: 'a/b', type: 'replay', replay: aReplay() }).replay).not.toBeNull();
  });
});
