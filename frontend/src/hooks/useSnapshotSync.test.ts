import { act, renderHook, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';

import { anEvent } from '@/test/uiKitBuilders';
import type { NeuroRobotEvent } from '@/types';

import { type SnapshotVersions, useSnapshotSync } from './useSnapshotSync';

/** A fetch whose answers the test hands out one by one. */
function controlledFetch() {
  const resolvers: Array<(value: SnapshotVersions) => void> = [];
  const rejecters: Array<(reason: Error) => void> = [];
  const fetchSnapshot = vi.fn(
    () =>
      new Promise<SnapshotVersions>((resolve, reject) => {
        resolvers.push(resolve);
        rejecters.push(reject);
      }),
  );
  return {
    fetchSnapshot,
    /** Answers the oldest unanswered fetch. */
    answer: async (version = 5): Promise<void> => {
      const next = resolvers.shift();
      rejecters.shift();
      await act(async () => {
        next?.({ sessionVersion: version, stateVersion: null, leaderboardVersion: null });
        await Promise.resolve();
      });
    },
    fail: async (): Promise<void> => {
      resolvers.shift();
      const next = rejecters.shift();
      await act(async () => {
        next?.(new Error('network'));
        await Promise.resolve();
      });
    },
  };
}

describe('useSnapshotSync', () => {
  // Red when an event accepted during a load is applied at once or in the wrong order, or an old one is applied.
  it('T26 events accepted during a load are buffered, then applied in order; those older than the loaded counters are dropped', async () => {
    const control = controlledFetch();
    const applyEvent = vi.fn<(event: NeuroRobotEvent) => void>();
    const { result } = renderHook(() => useSnapshotSync({ fetchSnapshot: control.fetchSnapshot, applyEvent }));
    act(() => {
      void result.current.resync();
    });
    const older = anEvent('session.updated', 3);
    const first = anEvent('session.paused', 6);
    const second = anEvent('session.resumed', 7);

    act(() => {
      expect(result.current.accept(first)).toBe('ignore');
      result.current.accept(older);
      result.current.accept(second);
    });
    expect(applyEvent).not.toHaveBeenCalled();
    expect(result.current.syncing).toBe(true);
    await control.answer(5);

    expect(applyEvent.mock.calls.map(([event]) => event)).toEqual([first, second]);
    expect(result.current.syncing).toBe(false);
  });

  // Red when every gap starts its own load: the burst of gaps must cost one follow-up load, not a storm.
  it('T27 two gap events during one load cause exactly one follow-up load', async () => {
    const control = controlledFetch();
    const { result } = renderHook(() => useSnapshotSync({ fetchSnapshot: control.fetchSnapshot, applyEvent: vi.fn() }));
    act(() => {
      void result.current.resync();
    });
    await control.answer(5);
    expect(control.fetchSnapshot).toHaveBeenCalledTimes(1);

    act(() => {
      expect(result.current.accept(anEvent('session.paused', 50))).toBe('gap');
    });
    expect(control.fetchSnapshot).toHaveBeenCalledTimes(2);
    act(() => {
      result.current.accept(anEvent('session.paused', 51));
      result.current.accept(anEvent('session.paused', 52));
    });
    await control.answer(5);
    expect(control.fetchSnapshot).toHaveBeenCalledTimes(3);
    act(() => {
      result.current.accept(anEvent('session.paused', 60));
    });
    await control.answer(5);

    expect(control.fetchSnapshot).toHaveBeenCalledTimes(3);
    expect(result.current.syncing).toBe(false);
  });

  // Red when the option is ignored: a session event must start a load only with `refetchOnSessionEvent`.
  it('T28 with refetchOnSessionEvent a session.paused event applies and starts a load; without it no load', async () => {
    const withOption = controlledFetch();
    const plain = controlledFetch();
    const a = renderHook(() => useSnapshotSync({ fetchSnapshot: withOption.fetchSnapshot, applyEvent: vi.fn(), refetchOnSessionEvent: true }));
    const b = renderHook(() => useSnapshotSync({ fetchSnapshot: plain.fetchSnapshot, applyEvent: vi.fn() }));
    act(() => {
      void a.result.current.resync();
      void b.result.current.resync();
    });
    await withOption.answer(5);
    await plain.answer(5);

    act(() => {
      expect(a.result.current.accept(anEvent('session.paused', 6))).toBe('apply');
      expect(b.result.current.accept(anEvent('session.paused', 6))).toBe('apply');
    });

    expect(withOption.fetchSnapshot).toHaveBeenCalledTimes(2);
    expect(plain.fetchSnapshot).toHaveBeenCalledTimes(1);
  });

  // Red when `syncing` stays true after a failed load, or the counters are lost, or the next resync does not load.
  it('T29 a failed load ends syncing, keeps the counters, and the next resync loads again', async () => {
    const control = controlledFetch();
    const applyEvent = vi.fn();
    const { result } = renderHook(() => useSnapshotSync({ fetchSnapshot: control.fetchSnapshot, applyEvent }));
    act(() => {
      void result.current.resync();
    });
    await control.answer(5);
    act(() => {
      void result.current.resync();
    });
    expect(result.current.syncing).toBe(true);

    await control.fail();

    expect(result.current.syncing).toBe(false);
    act(() => {
      expect(result.current.accept(anEvent('session.paused', 6))).toBe('apply');
    });
    act(() => {
      void result.current.resync();
    });
    expect(control.fetchSnapshot).toHaveBeenCalledTimes(3);
    await control.answer(8);
    await waitFor(() => {
      expect(result.current.syncing).toBe(false);
    });
  });

  // Red when a missing step starts a full resync instead of telling the replay which attempt to refetch.
  it('T30 a step gap calls onStepGap(attemptId) and does not load', async () => {
    const control = controlledFetch();
    const onStepGap = vi.fn();
    const { result } = renderHook(() => useSnapshotSync({ fetchSnapshot: control.fetchSnapshot, applyEvent: vi.fn(), onStepGap }));
    act(() => {
      void result.current.resync();
    });
    await control.answer(5);
    const step = (stepNo: number) => anEvent('attempt.step', 5, { attemptId: 'a7', step: { ...anEvent('attempt.step', 5).data.step, stepNo } });

    act(() => {
      expect(result.current.accept(step(1))).toBe('apply');
      expect(result.current.accept(step(3))).toBe('gap');
    });

    expect(onStepGap).toHaveBeenCalledWith('a7');
    expect(control.fetchSnapshot).toHaveBeenCalledTimes(1);
  });

  // Red when a gap that has no step attempt (or no handler) does not resync.
  it('T30b a gap without an onStepGap handler resyncs; an event arriving before any load starts the first load', async () => {
    const control = controlledFetch();
    const { result } = renderHook(() => useSnapshotSync({ fetchSnapshot: control.fetchSnapshot, applyEvent: vi.fn() }));

    act(() => {
      result.current.accept(anEvent('session.paused', 6));
    });
    expect(control.fetchSnapshot).toHaveBeenCalledTimes(1);
    await control.answer(5);
    act(() => {
      result.current.accept(anEvent('session.paused', 40));
    });

    expect(control.fetchSnapshot).toHaveBeenCalledTimes(2);
  });

  // Red when a gap inside the buffer after the first load is applied instead of reloading.
  it('T30c a failed load still judges the buffered events against the kept counters', async () => {
    const control = controlledFetch();
    const applyEvent = vi.fn();
    const { result } = renderHook(() => useSnapshotSync({ fetchSnapshot: control.fetchSnapshot, applyEvent }));
    act(() => {
      void result.current.resync();
    });
    await control.answer(5);
    act(() => {
      void result.current.resync();
    });
    const buffered = anEvent('session.paused', 6);
    act(() => {
      result.current.accept(buffered);
    });

    await control.fail();

    expect(applyEvent).toHaveBeenCalledWith(buffered);
  });
});
