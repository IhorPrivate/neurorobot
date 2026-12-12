import { act, renderHook } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { aStep } from '@/test/uiKitBuilders';

import { useReplayPlayer } from './useReplayPlayer';

const TICK = 400;
const steps = [1, 2, 3].map((stepNo) => aStep({ stepNo }));

describe('useReplayPlayer', () => {
  beforeEach(() => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  const tick = (times = 1): void => {
    act(() => {
      vi.advanceTimersByTime(TICK * times);
    });
  };

  // Red when a tick advances two steps, or the player does not stop at the end.
  it('T37 useReplayPlayer: play advances one index per tickIntervalMs, stops at total with playing false', () => {
    const { result } = renderHook(() => useReplayPlayer(steps, TICK));
    expect(result.current).toMatchObject({ index: 0, playing: false });

    act(() => {
      result.current.play();
    });
    expect(result.current.playing).toBe(true);
    tick();
    expect(result.current.index).toBe(1);
    tick();
    expect(result.current.index).toBe(2);
    tick();

    expect(result.current).toMatchObject({ index: 3, playing: false });
    tick(2);
    expect(result.current.index).toBe(3);
  });

  // Red when `seek` does not clamp: after seek(-3) the next tick would not land on step 1.
  it('T38 seek(-3) goes to 0, seek(99) to total, pause stops, play at the end restarts at 0, unmount clears the timer', () => {
    const { result, unmount } = renderHook(() => useReplayPlayer(steps, TICK));

    act(() => {
      result.current.seek(-3);
    });
    expect(result.current.index).toBe(0);
    act(() => {
      result.current.play();
    });
    tick();
    expect(result.current.index).toBe(1);
    act(() => {
      result.current.pause();
    });
    tick(3);
    expect(result.current).toMatchObject({ index: 1, playing: false });
    act(() => {
      result.current.seek(99);
    });
    expect(result.current.index).toBe(3);
    act(() => {
      result.current.play();
    });
    expect(result.current).toMatchObject({ index: 0, playing: true });
    expect(vi.getTimerCount()).toBeGreaterThan(0);

    unmount();

    expect(vi.getTimerCount()).toBe(0);
  });

  // Red when playing without steps starts a timer or reports playing.
  it('T38b play without steps does nothing', () => {
    const { result } = renderHook(() => useReplayPlayer([], TICK));

    act(() => {
      result.current.play();
    });

    expect(result.current).toMatchObject({ index: 0, playing: false });
    expect(vi.getTimerCount()).toBe(0);
  });
});
