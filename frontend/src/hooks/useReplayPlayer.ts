import { FEATURE } from '@/constants/features';
import type { AttemptStepDto } from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/** Result of `useReplayPlayer`. */
export interface UseReplayPlayerResult {
  /** Index of the step shown now. */
  index: number;
  playing: boolean;
  play: () => void;
  pause: () => void;
  seek: (index: number) => void;
}

/**
 * Plays recorded steps at the pace of the level.
 *
 * @param steps - steps of an attempt, in order
 * @param tickIntervalMs - pace of the level, ms per step
 * @returns the playback position and its controls
 * @throws Error not implemented in the skeleton: feature/05-ui-kit
 */
export function useReplayPlayer(steps: readonly AttemptStepDto[], tickIntervalMs: number): UseReplayPlayerResult {
  return notImplemented(FEATURE.UI_KIT, steps, tickIntervalMs);
}
