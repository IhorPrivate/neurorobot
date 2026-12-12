import { act, renderHook, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';

import { anEvent, aStep } from '@/test/uiKitBuilders';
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
    answer: async (version = 5, stateVersion: number | null = null): Promise<void> => {
      const next = resolvers.shift();
      rejecters.shift();
      await act(async () => {
        next?.({ sessionVersion: version, stateVersion, leaderboardVersion: null });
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

  const finished = (stateVersion: number, participantId = 'p1') => anEvent('attempt.finished', 5, { participantId, stateVersion });
  const stepEvent = (attemptId: string, stepNo: number) => anEvent('attempt.step', 5, { attemptId, step: { ...aStep(), stepNo } });
  const loaded = async (options: { stateVersion?: number | null; onStepGap?: (id: string) => void } = {}) => {
    const control = controlledFetch();
    const applyEvent = vi.fn<(event: NeuroRobotEvent) => void>();
    const hook = renderHook(() =>
      useSnapshotSync({ fetchSnapshot: control.fetchSnapshot, applyEvent, ...(options.onStepGap ? { onStepGap: options.onStepGap } : {}) }),
    );
    act(() => {
      void hook.result.current.resync();
    });
    await control.answer(5, options.stateVersion ?? null);
    return { control, applyEvent, ...hook };
  };

  // Red when a resync during a load schedules nothing: events lost while the socket was down stay lost.
  it('T29b resync() while a fetch runs causes one more fetch after it; a resync during a failing fetch retries once', async () => {
    const control = controlledFetch();
    const { result } = renderHook(() => useSnapshotSync({ fetchSnapshot: control.fetchSnapshot, applyEvent: vi.fn() }));
    act(() => {
      void result.current.resync();
      void result.current.resync();
    });
    expect(control.fetchSnapshot).toHaveBeenCalledTimes(1);

    await control.answer(5);
    await waitFor(() => {
      expect(control.fetchSnapshot).toHaveBeenCalledTimes(2);
    });
    expect(result.current.syncing).toBe(true);
    await control.answer(5);
    await waitFor(() => {
      expect(result.current.syncing).toBe(false);
    });

    act(() => {
      void result.current.resync();
      void result.current.resync();
    });
    await control.fail();
    await waitFor(() => {
      expect(control.fetchSnapshot).toHaveBeenCalledTimes(4);
    });
    await control.answer(5);
    await waitFor(() => {
      expect(result.current.syncing).toBe(false);
    });
    expect(control.fetchSnapshot).toHaveBeenCalledTimes(4);
  });

  // Red when a session event applied from the buffer does not ask for the player refetch, or an event already in the snapshot does.
  it('T28b refetchOnSessionEvent: a session event buffered during a load and newer than the snapshot starts a second fetch; one the snapshot holds does not', async () => {
    const newer = controlledFetch();
    const appliedNewer = vi.fn<(event: NeuroRobotEvent) => void>();
    const a = renderHook(() => useSnapshotSync({ fetchSnapshot: newer.fetchSnapshot, applyEvent: appliedNewer, refetchOnSessionEvent: true }));
    act(() => {
      void a.result.current.resync();
    });
    const paused = anEvent('session.paused', 6);
    act(() => {
      a.result.current.accept(paused);
    });
    await newer.answer(5);
    expect(appliedNewer).toHaveBeenCalledTimes(1);
    expect(appliedNewer).toHaveBeenCalledWith(paused);
    await waitFor(() => {
      expect(newer.fetchSnapshot).toHaveBeenCalledTimes(2);
    });
    await newer.answer(6);

    const same = controlledFetch();
    const b = renderHook(() => useSnapshotSync({ fetchSnapshot: same.fetchSnapshot, applyEvent: vi.fn(), refetchOnSessionEvent: true }));
    act(() => {
      void b.result.current.resync();
    });
    act(() => {
      b.result.current.accept(anEvent('session.paused', 6));
    });
    await same.answer(6);
    await waitFor(() => {
      expect(b.result.current.syncing).toBe(false);
    });
    expect(same.fetchSnapshot).toHaveBeenCalledTimes(1);
  });

  // Red when the step counter stays at the old value after a step gap: every later step is a gap again.
  it('T30d with onStepGap, steps 1, 2, 4, 5, 6 give apply, apply, gap, apply, apply and one onStepGap; the same through the buffer of a load', async () => {
    const onStepGap = vi.fn<(id: string) => void>();
    const live = await loaded({ onStepGap });
    let verdicts: string[] = [];
    act(() => {
      verdicts = [1, 2, 4, 5, 6].map((n) => live.result.current.accept(stepEvent('a1', n)));
    });

    expect(verdicts).toEqual(['apply', 'apply', 'gap', 'apply', 'apply']);
    expect(onStepGap).toHaveBeenCalledTimes(1);
    expect(onStepGap).toHaveBeenCalledWith('a1');
    expect(live.control.fetchSnapshot).toHaveBeenCalledTimes(1);

    const control = controlledFetch();
    const applyEvent = vi.fn<(event: NeuroRobotEvent) => void>();
    const gap = vi.fn<(id: string) => void>();
    const buffered = renderHook(() => useSnapshotSync({ fetchSnapshot: control.fetchSnapshot, applyEvent, onStepGap: gap }));
    act(() => {
      void buffered.result.current.resync();
    });
    act(() => {
      [1, 2, 4, 5, 6].forEach((n) => buffered.result.current.accept(stepEvent('a1', n)));
    });
    await control.answer(5);

    expect(applyEvent.mock.calls.map(([event]) => (event.type === 'attempt.step' ? event.data.step.stepNo : 0))).toEqual([1, 2, 5, 6]);
    expect(gap).toHaveBeenCalledTimes(1);
  });

  // Red when the gap event is thrown away: the player's own command raises the version, so every attempt result would be lost.
  it('T30e a gap event is judged again against the fetched counters: equal version applies, still ahead gets one follow-up fetch, then it is dropped', async () => {
    const equal = await loaded({ stateVersion: 5 });
    const event = finished(7);
    act(() => {
      expect(equal.result.current.accept(event)).toBe('gap');
    });
    expect(equal.control.fetchSnapshot).toHaveBeenCalledTimes(2);
    await equal.control.answer(7, 7);
    await waitFor(() => {
      expect(equal.result.current.syncing).toBe(false);
    });
    expect(equal.applyEvent).toHaveBeenCalledTimes(1);
    expect(equal.applyEvent).toHaveBeenCalledWith(event);
    expect(equal.control.fetchSnapshot).toHaveBeenCalledTimes(2);

    const ahead = await loaded({ stateVersion: 5 });
    act(() => {
      ahead.result.current.accept(finished(7));
    });
    await ahead.control.answer(5, 5);
    await waitFor(() => {
      expect(ahead.control.fetchSnapshot).toHaveBeenCalledTimes(3);
    });
    await ahead.control.answer(5, 5);
    await waitFor(() => {
      expect(ahead.result.current.syncing).toBe(false);
    });

    expect(ahead.applyEvent).not.toHaveBeenCalled();
    expect(ahead.control.fetchSnapshot).toHaveBeenCalledTimes(3);
  });

  // Red when noteVersions replaces a counter instead of raising it, or a note given during a load is lost.
  it('T30f noteVersions raises the counter by one so the next event applies without a fetch, and never lowers it', async () => {
    const raised = await loaded({ stateVersion: 5 });
    act(() => {
      raised.result.current.noteVersions({ stateVersion: 6 });
    });
    act(() => {
      expect(raised.result.current.accept(finished(7))).toBe('apply');
    });
    expect(raised.control.fetchSnapshot).toHaveBeenCalledTimes(1);

    const lowered = await loaded({ stateVersion: 5 });
    act(() => {
      lowered.result.current.noteVersions({ stateVersion: 6 });
      lowered.result.current.noteVersions({ stateVersion: 3 });
    });
    act(() => {
      expect(lowered.result.current.accept(finished(7))).toBe('apply');
      expect(lowered.result.current.accept(finished(5))).toBe('ignore');
    });

  });

  // Red when a noted version two above the known one is absorbed (N1a): both events of the skipped version would be ignored without a fetch.
  it('T30g a noted version of known + 2 starts exactly one refetch, and the events of the skipped version apply once', async () => {
    const { result, control, applyEvent } = await loaded({ stateVersion: 5 });
    act(() => {
      result.current.noteVersions({ stateVersion: 7 });
    });
    expect(control.fetchSnapshot).toHaveBeenCalledTimes(2);
    const model = anEvent('model.updated', 5, { participantId: 'p1', stateVersion: 6 });
    const training = finished(6);
    act(() => {
      result.current.accept(model);
      result.current.accept(training);
    });
    await control.answer(5, 6);
    await waitFor(() => {
      expect(result.current.syncing).toBe(false);
    });

    expect(applyEvent.mock.calls.map(([event]) => event)).toEqual([model, training]);
    act(() => {
      expect(result.current.accept(training)).toBe('ignore');
      result.current.noteVersions({ stateVersion: 7 });
      expect(result.current.accept(finished(8))).toBe('apply');
    });
    expect(control.fetchSnapshot).toHaveBeenCalledTimes(2);
  });

  // Red when a version noted during a load is laid over an older snapshot (N1b), or when the extra load repeats.
  it('T30h a version noted during a load and newer than the fetched snapshot causes one more load, no loop', async () => {
    const control = controlledFetch();
    const applyEvent = vi.fn<(event: NeuroRobotEvent) => void>();
    const { result } = renderHook(() => useSnapshotSync({ fetchSnapshot: control.fetchSnapshot, applyEvent }));
    act(() => {
      void result.current.resync();
    });
    act(() => {
      result.current.noteVersions({ stateVersion: 6 });
    });
    await control.answer(5, 4);
    expect(control.fetchSnapshot).toHaveBeenCalledTimes(2);
    expect(result.current.syncing).toBe(true);
    await control.answer(5, 6);
    await waitFor(() => {
      expect(result.current.syncing).toBe(false);
    });

    expect(control.fetchSnapshot).toHaveBeenCalledTimes(2);
    act(() => {
      expect(result.current.accept(finished(7))).toBe('apply');
    });
    expect(control.fetchSnapshot).toHaveBeenCalledTimes(2);
  });
});
