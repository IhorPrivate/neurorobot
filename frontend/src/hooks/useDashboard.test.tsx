import { act, renderHook } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';

import type { AdminSignal } from '@/context/AdminScopeContext';
import { getAdminDashboard } from '@/services/sessionService';
import { aDashboard, aFinished, anAnalytics, aMe, aProblem, aRow, aSessionOf, aStatus, participantIdOf } from '@/test/adminBuilders';
import { deferred } from '@/test/renderAdmin';
import { aBoard, aStep, anEvent } from '@/test/uiKitBuilders';

import { useDashboard } from './useDashboard';

vi.mock('@/services/sessionService', () => ({ getAdminDashboard: vi.fn() }));

afterEach(() => {
  vi.useRealTimers();
});

const loadedHook = async (dashboard = aDashboard({ session: aSessionOf(5), leaderboard: aBoard({ version: 3 }) })) => {
  vi.mocked(getAdminDashboard).mockResolvedValueOnce(dashboard);
  const hook = renderHook(({ id }: { id: string | null }) => useDashboard(id, aMe()), { initialProps: { id: 's1' } });
  await act(async () => { await hook.result.current.sync.fetchSnapshot(); });
  return hook;
};

describe('useDashboard snapshot', () => {
  // Red when `stateVersion: 0` or the wrong counters are returned.
  it('T23 fetchSnapshot stores the dashboard and returns the versions', async () => {
    const hook = await loadedHook();
    expect(hook.result.current.dashboard?.session.version).toBe(5);

    vi.mocked(getAdminDashboard).mockResolvedValueOnce(aDashboard({ session: aSessionOf(8), leaderboard: aBoard({ version: 6 }) }));
    let versions: unknown;
    await act(async () => { versions = await hook.result.current.sync.fetchSnapshot(); });
    expect(versions).toEqual({ sessionVersion: 8, stateVersion: null, leaderboardVersion: 6 });
    expect(getAdminDashboard).toHaveBeenLastCalledWith('s1');
  });

  it('T23b a 401 signs the teacher out; another failure keeps the old dashboard, is stored and rethrown', async () => {
    const hook = await loadedHook();
    const signals: AdminSignal[] = [];
    hook.result.current.subscribe((s) => { signals.push(s); });

    vi.mocked(getAdminDashboard).mockRejectedValueOnce(new Error('Network Error'));
    await act(async () => { await expect(hook.result.current.sync.fetchSnapshot()).rejects.toThrow('Network Error'); });
    expect(hook.result.current.dashboard?.session.version).toBe(5);
    expect(hook.result.current.error?.status).toBe(0);
    expect(hook.result.current.admin).not.toBeNull();

    vi.mocked(getAdminDashboard).mockRejectedValueOnce(aProblem('UNAUTHENTICATED', 401));
    await act(async () => { await expect(hook.result.current.sync.fetchSnapshot()).rejects.toMatchObject({ status: 401 }); });
    expect(hook.result.current.admin).toBeNull();
  });

  it('T23c without a session there is nothing to load, refresh does nothing, and the dashboard of another session is hidden', async () => {
    const none = renderHook(() => useDashboard(null, aMe()));
    await expect(none.result.current.sync.fetchSnapshot()).rejects.toThrow('No session');
    await act(async () => { await none.result.current.refresh(); });
    expect(getAdminDashboard).not.toHaveBeenCalled();

    const hook = await loadedHook();
    hook.rerender({ id: 's2' });
    expect(hook.result.current.dashboard).toBeNull();

    vi.mocked(getAdminDashboard).mockRejectedValueOnce(new Error('x'));
    hook.rerender({ id: 's1' });
    await act(async () => { await hook.result.current.refresh(); });
    expect(hook.result.current.error).not.toBeNull();
  });

  it('T23d an answer for a session that is no longer shown is dropped', async () => {
    const late = deferred<ReturnType<typeof aDashboard>>();
    vi.mocked(getAdminDashboard).mockReturnValueOnce(late.promise);
    const hook = renderHook(({ id }: { id: string | null }) => useDashboard(id, aMe()), { initialProps: { id: 's1' } });
    let pending!: Promise<unknown>;
    act(() => { pending = hook.result.current.sync.fetchSnapshot(); });
    hook.rerender({ id: 's2' });
    late.resolve(aDashboard());
    await act(async () => { await pending; });
    expect(hook.result.current.dashboard).toBeNull();

    const failing = deferred<never>();
    vi.mocked(getAdminDashboard).mockReturnValueOnce(failing.promise);
    hook.rerender({ id: 's1' });
    let second!: Promise<unknown>;
    act(() => { second = hook.result.current.sync.fetchSnapshot().catch(() => 'failed'); });
    hook.rerender({ id: 's3' });
    failing.reject(aProblem('UNAUTHENTICATED', 401));
    await act(async () => { await second; });
    expect(hook.result.current.admin).not.toBeNull();
  });
});

describe('useDashboard events', () => {
  // Red when the listener is told before the reducer ran, or the fan-out is missing.
  it('T24 applyEvent dispatches into the state and signals subscribers; onStepGap signals stepGap', async () => {
    const hook = await loadedHook(aDashboard({ session: aSessionOf(5), participants: [aRow('Anna')] }));
    const signals: AdminSignal[] = [];
    const off = hook.result.current.subscribe((s) => { signals.push(s); });
    const event = anEvent('attempt.step', 6, { participantId: participantIdOf('Anna'), attemptId: 'a9', step: aStep() });

    act(() => { hook.result.current.sync.applyEvent(event); });
    expect(hook.result.current.dashboard?.participants[0]?.activeAttemptId).toBe('a9');
    expect(signals).toEqual([{ kind: 'event', event }]);

    act(() => { hook.result.current.sync.onStepGap?.('a9'); });
    expect(signals[1]).toEqual({ kind: 'stepGap', attemptId: 'a9' });

    off();
    act(() => { hook.result.current.sync.applyEvent(anEvent('session.updated', 7)); });
    expect(signals).toHaveLength(2);
  });

  it('T24b a fetch signals loaded', async () => {
    const hook = renderHook(() => useDashboard('s1', aMe()));
    const signals: AdminSignal[] = [];
    hook.result.current.subscribe((s) => { signals.push(s); });
    vi.mocked(getAdminDashboard).mockResolvedValueOnce(aDashboard());
    await act(async () => { await hook.result.current.sync.fetchSnapshot(); });
    expect(signals).toEqual([{ kind: 'loaded' }]);
  });

  // Red when every finished attempt loads the dashboard (no debounce), or the load replaces more than `analytics`.
  it('T24c three attempt.finished within 3 s give one dashboard call that replaces only analytics', async () => {
    const hook = await loadedHook(aDashboard({ session: aSessionOf(5), participants: [aRow('Anna')], analytics: anAnalytics({ attemptsTotal: 1 }) }));
    vi.useFakeTimers();
    vi.mocked(getAdminDashboard).mockClear();
    vi.mocked(getAdminDashboard).mockResolvedValue(aDashboard({ session: aSessionOf(99), participants: [], analytics: anAnalytics({ attemptsTotal: 3 }) }));
    const finished = (n: number) => aFinished(6 + n, 'Anna');

    act(() => { hook.result.current.sync.applyEvent(finished(0)); });
    await act(async () => { await vi.advanceTimersByTimeAsync(1000); });
    act(() => { hook.result.current.sync.applyEvent(finished(1)); });
    await act(async () => { await vi.advanceTimersByTimeAsync(1000); });
    act(() => { hook.result.current.sync.applyEvent(finished(2)); });
    expect(getAdminDashboard).not.toHaveBeenCalled();
    await act(async () => { await vi.advanceTimersByTimeAsync(1000); });

    expect(getAdminDashboard).toHaveBeenCalledTimes(1);
    await act(async () => { await vi.advanceTimersByTimeAsync(3000); });
    expect(getAdminDashboard).toHaveBeenCalledTimes(1);
    expect(hook.result.current.dashboard?.analytics.attemptsTotal).toBe(3);
    expect(hook.result.current.dashboard?.session.version).toBe(5);
    expect(hook.result.current.dashboard?.participants).toHaveLength(1);
  });

  it('T24d only totals-changing events schedule the load; a failed analytics load is ignored, a 401 signs out', async () => {
    const hook = await loadedHook();
    vi.useFakeTimers();
    vi.mocked(getAdminDashboard).mockClear();

    act(() => { hook.result.current.sync.applyEvent(anEvent('training.progress', 6, { status: 'RUNNING' })); });
    act(() => { hook.result.current.sync.applyEvent(anEvent('model.updated', 7)); });
    await act(async () => { await vi.advanceTimersByTimeAsync(4000); });
    expect(getAdminDashboard).not.toHaveBeenCalled();

    vi.mocked(getAdminDashboard).mockRejectedValueOnce(new Error('x'));
    act(() => { hook.result.current.sync.applyEvent(anEvent('training.progress', 8, { status: 'QUEUED' })); });
    await act(async () => { await vi.advanceTimersByTimeAsync(3000); });
    expect(getAdminDashboard).toHaveBeenCalledTimes(1);
    expect(hook.result.current.admin).not.toBeNull();

    vi.mocked(getAdminDashboard).mockRejectedValueOnce(aProblem('UNAUTHENTICATED', 401));
    act(() => { hook.result.current.sync.applyEvent(anEvent('training.finished', 9, { participantId: 'zz' })); });
    await act(async () => { await vi.advanceTimersByTimeAsync(3000); });
    expect(hook.result.current.admin).toBeNull();
  });

  it('T24e a pending analytics load is dropped when the session changes or the hook unmounts', async () => {
    const hook = await loadedHook();
    vi.useFakeTimers();
    vi.mocked(getAdminDashboard).mockClear();
    act(() => { hook.result.current.sync.applyEvent(aStatus(6, 'Anna', 'ONLINE')); });
    hook.unmount();
    await act(async () => { await vi.advanceTimersByTimeAsync(5000); });
    expect(getAdminDashboard).not.toHaveBeenCalled();

    const second = await loadedHook();
    vi.mocked(getAdminDashboard).mockClear();
    const late = deferred<ReturnType<typeof aDashboard>>();
    vi.mocked(getAdminDashboard).mockReturnValueOnce(late.promise);
    act(() => { second.result.current.sync.applyEvent(aStatus(6, 'Anna', 'ONLINE')); });
    await act(async () => { await vi.advanceTimersByTimeAsync(3000); });
    expect(getAdminDashboard).toHaveBeenCalledTimes(1);
    second.rerender({ id: 's1' });
    late.resolve(aDashboard({ analytics: anAnalytics({ attemptsTotal: 40 }) }));
    await act(async () => { await vi.advanceTimersByTimeAsync(10); });
    expect(second.result.current.dashboard?.analytics.attemptsTotal).toBe(40);
  });
});
