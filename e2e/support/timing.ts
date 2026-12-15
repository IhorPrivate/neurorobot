import { test } from '@playwright/test';

/**
 * Runs `fn`, measures its wall time and adds the test annotation `<label>: <ms> ms` (shown in the
 * HTML report). The case compares `ms` with its budget itself: a value over budget fails the case
 * and goes to the owner of the slow part.
 */
export async function measure<T>(label: string, fn: () => Promise<T>): Promise<{ result: T; ms: number }> {
  const started = performance.now();
  const result = await fn();
  const ms = Math.round(performance.now() - started);
  test.info().annotations.push({ type: 'timing', description: `${label}: ${String(ms)} ms` });
  return { result, ms };
}
