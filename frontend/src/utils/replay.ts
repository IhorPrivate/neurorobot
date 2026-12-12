import type { AttemptStepDto, EnvironmentStateDto } from '@/types';

/**
 * Keeps a replay index inside `0..total` (0 = initial state, k = after step k).
 *
 * @param index - wanted index
 * @param total - number of steps
 * @returns a whole number between 0 and `total`
 */
export function clampIndex(index: number, total: number): number {
  if (!Number.isFinite(index)) return 0;
  return Math.min(Math.max(Math.trunc(index), 0), Math.max(total, 0));
}

/**
 * The index after one more step; stays at the end.
 *
 * @param index - current index
 * @param total - number of steps
 * @returns `index + 1`, at most `total`
 */
export function nextIndex(index: number, total: number): number {
  return clampIndex(index + 1, total);
}

/**
 * The environment state shown at a replay index.
 *
 * @param initial - state before the first step
 * @param steps - recorded steps
 * @param index - 0 for the initial state, k for the state after step k
 * @returns the state at the clamped index
 */
export function stateAt(
  initial: EnvironmentStateDto,
  steps: readonly AttemptStepDto[],
  index: number,
): EnvironmentStateDto {
  const at = clampIndex(index, steps.length);
  return at === 0 ? initial : (steps[at - 1]?.state ?? initial);
}
