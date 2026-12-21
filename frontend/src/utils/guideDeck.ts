import { GUIDE_SWIPE_MIN } from '@/constants/guide';

/**
 * Clamps `index` to 0..count-1 (0 for an empty deck).
 *
 * @param index - wanted index
 * @param count - number of slides
 */
export function clampIndex(index: number, count: number): number {
  return Math.max(0, Math.min(index, count - 1));
}

/**
 * Slide index of a URL fragment: `#3` -> 2; anything that is not a whole number -> 0; clamped to 0..count-1.
 *
 * @param hash - `location.hash`, with or without the leading `#`
 * @param count - number of slides
 */
export function slideIndexOfHash(hash: string, count: number): number {
  const value = hash.startsWith('#') ? hash.slice(1) : hash;
  if (!/^\d+$/.test(value)) return 0;
  return clampIndex(Number(value) - 1, count);
}

/**
 * Step of a horizontal swipe: at least 48 px and more than twice the vertical move; left -> next (1), right -> previous (-1).
 *
 * @param dx - horizontal move, pointer up minus pointer down
 * @param dy - vertical move
 */
export function swipeStep(dx: number, dy: number): -1 | 0 | 1 {
  if (Math.abs(dx) < GUIDE_SWIPE_MIN || Math.abs(dx) <= 2 * Math.abs(dy)) return 0;
  return dx < 0 ? 1 : -1;
}

/**
 * Step of a key: ArrowRight, PageDown, Space -> 1; ArrowLeft, PageUp -> -1; Home -> 'first'; End -> 'last'; others -> null.
 *
 * @param key - `KeyboardEvent.key`
 */
export function keyStep(key: string): -1 | 1 | 'first' | 'last' | null {
  switch (key) {
    case 'ArrowRight':
    case 'PageDown':
    case ' ':
      return 1;
    case 'ArrowLeft':
    case 'PageUp':
      return -1;
    case 'Home':
      return 'first';
    case 'End':
      return 'last';
    default:
      return null;
  }
}

/**
 * Where the exit link of a deck leads: `state.from` when it is a string starting with `/player/` or `/admin`, else `fallback`.
 *
 * @param state - `location.state`, untrusted
 * @param fallback - path used otherwise
 */
export function guideExitPath(state: unknown, fallback: string): string {
  if (typeof state !== 'object' || state === null || !('from' in state)) return fallback;
  const { from } = state;
  if (typeof from !== 'string') return fallback;
  return from.startsWith('/player/') || from.startsWith('/admin') ? from : fallback;
}

/**
 * The element of a non-empty list at `index` clamped to 0..length-1 (a non-integer index counts as 0), with that index.
 *
 * @param list - a non-empty list
 * @param index - wanted index, untrusted
 */
export function clampedItem<T>(list: readonly [T, ...T[]], index: number): { index: number; item: T } {
  const at = Number.isInteger(index) ? clampIndex(index, list.length) : 0;
  return { index: at, item: list.reduce((found, item, i) => (i === at ? item : found), list[0]) };
}
