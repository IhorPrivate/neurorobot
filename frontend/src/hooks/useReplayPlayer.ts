import { useCallback, useEffect, useState } from 'react';

import type { AttemptStepDto } from '@/types';
import { clampIndex, nextIndex } from '@/utils/replay';

/** Result of `useReplayPlayer`. */
export interface UseReplayPlayerResult {
  /** Index of the step shown now: 0 is the initial state, k the state after step k. */
  index: number;
  playing: boolean;
  /** Starts playing; at the end it restarts from 0; does nothing without steps. */
  play: () => void;
  pause: () => void;
  /** Jumps to an index, clamped to `0..steps.length`. */
  seek: (index: number) => void;
}

interface PlayerState {
  index: number;
  playing: boolean;
}

/**
 * Plays recorded steps at the pace of the level: one step per tick, stops at the end.
 *
 * @param steps - steps of an attempt, in order
 * @param tickIntervalMs - pace of the level, ms per step
 * @returns the playback position and its controls
 */
export function useReplayPlayer(steps: readonly AttemptStepDto[], tickIntervalMs: number): UseReplayPlayerResult {
  const total = steps.length;
  const [state, setState] = useState<PlayerState>({ index: 0, playing: false });
  const playing = state.playing && total > 0;

  useEffect(() => {
    if (!playing) return undefined;
    const timer = setInterval(() => {
      setState((s) => {
        const index = nextIndex(s.index, total);
        return { index, playing: index < total };
      });
    }, Math.max(tickIntervalMs, 1));
    return () => {
      clearInterval(timer);
    };
  }, [playing, tickIntervalMs, total]);

  const play = useCallback(() => {
    if (total === 0) return;
    setState((s) => ({ index: s.index >= total ? 0 : s.index, playing: true }));
  }, [total]);
  const pause = useCallback(() => {
    setState((s) => ({ ...s, playing: false }));
  }, []);
  const seek = useCallback(
    (index: number) => {
      const clamped = clampIndex(index, total);
      setState((s) => ({ index: clamped, playing: s.playing && clamped < total }));
    },
    [total],
  );

  return { index: clampIndex(state.index, total), playing, play, pause, seek };
}
