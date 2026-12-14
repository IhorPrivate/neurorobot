import { act, renderHook, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';

import { inspectModelDiff } from '@/services/inspectorService';
import { aProblem } from '@/test/adminBuilders';
import { adminWrapper, anAdminContext, aScope, deferred } from '@/test/renderAdmin';
import { aDiff, anEvent } from '@/test/uiKitBuilders';

import { useInspectorDiff } from './useInspectorDiff';

vi.mock('@/services/inspectorService', () => ({ inspectModelDiff: vi.fn() }));

const mount = (from: string | null = null, sessionId = 's1') => {
  const scope = aScope();
  const context = anAdminContext();
  const hook = renderHook((props: { from: string | null; s: string }) => useInspectorDiff(props.s, 'p1', props.from), {
    initialProps: { from, s: sessionId },
    wrapper: adminWrapper({ scope: scope.value, context }),
  });
  return { ...hook, scope, context };
};

describe('useInspectorDiff', () => {
  // Red when a selection is not passed as `{ from }`, or the first answer is kept for a new selection.
  it('T34 no selection sends no params; a selection sends { from }; a changed selection refetches and an older answer is dropped', async () => {
    vi.mocked(inspectModelDiff).mockResolvedValue(aDiff({ changedCount: 1 }));
    const { result, rerender } = mount();
    expect(result.current.loading).toBe(true);
    await waitFor(() => { expect(result.current.diff?.changedCount).toBe(1); });
    expect(inspectModelDiff).toHaveBeenLastCalledWith('s1', 'p1', undefined);

    const older = deferred<ReturnType<typeof aDiff>>();
    vi.mocked(inspectModelDiff).mockReturnValueOnce(older.promise);
    rerender({ from: 'v1', s: 's1' });
    expect(inspectModelDiff).toHaveBeenLastCalledWith('s1', 'p1', { from: 'v1' });
    vi.mocked(inspectModelDiff).mockResolvedValueOnce(aDiff({ changedCount: 5 }));
    rerender({ from: 'v2', s: 's1' });
    await waitFor(() => { expect(result.current.diff?.changedCount).toBe(5); });
    older.resolve(aDiff({ changedCount: 9 }));
    await act(async () => { await Promise.resolve(); });
    expect(result.current.diff?.changedCount).toBe(5);
    expect(result.current.loading).toBe(false);
  });

  it('T34b an empty session id is idle; model.updated of this participant and a loaded signal reload', async () => {
    const idle = mount(null, '');
    expect(idle.result.current).toEqual({ diff: null, loading: false, error: null });
    expect(inspectModelDiff).not.toHaveBeenCalled();

    vi.mocked(inspectModelDiff).mockResolvedValue(aDiff());
    const { result, scope } = mount();
    await waitFor(() => { expect(result.current.diff).not.toBeNull(); });
    vi.mocked(inspectModelDiff).mockClear();

    act(() => { scope.emit({ kind: 'event', event: anEvent('model.updated', 5, { participantId: 'other' }) }); });
    act(() => { scope.emit({ kind: 'event', event: anEvent('session.paused', 6) }); });
    act(() => { scope.emit({ kind: 'stepGap', attemptId: 'a' }); });
    expect(inspectModelDiff).not.toHaveBeenCalled();
    act(() => { scope.emit({ kind: 'event', event: anEvent('model.updated', 7, { participantId: 'p1' }) }); });
    await waitFor(() => { expect(inspectModelDiff).toHaveBeenCalledTimes(1); });
    act(() => { scope.emit({ kind: 'loaded' }); });
    await waitFor(() => { expect(inspectModelDiff).toHaveBeenCalledTimes(2); });
  });

  it('T34c a failure is stored; a 401 also signs the teacher out; an answer after unmount is dropped', async () => {
    vi.mocked(inspectModelDiff).mockRejectedValueOnce(aProblem('UNAUTHENTICATED', 401));
    const out = mount();
    await waitFor(() => { expect(out.result.current.error?.status).toBe(401); });
    expect(out.context.dispatch).toHaveBeenCalledWith({ type: 'me/loaded', admin: null });

    vi.mocked(inspectModelDiff).mockRejectedValueOnce(new Error('Network Error'));
    const dead = mount();
    await waitFor(() => { expect(dead.result.current.error?.status).toBe(0); });

    const late = deferred<ReturnType<typeof aDiff>>();
    vi.mocked(inspectModelDiff).mockReturnValueOnce(late.promise);
    const gone = mount();
    gone.unmount();
    late.reject(new Error('x'));
    await act(async () => { await Promise.resolve(); });
    expect(gone.result.current.error).toBeNull();
    const late2 = deferred<ReturnType<typeof aDiff>>();
    vi.mocked(inspectModelDiff).mockReturnValueOnce(late2.promise);
    const gone2 = mount();
    gone2.unmount();
    late2.resolve(aDiff());
    await act(async () => { await Promise.resolve(); });
    expect(gone2.result.current.diff).toBeNull();
  });
});
