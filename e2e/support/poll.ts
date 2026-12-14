import { expect } from '@playwright/test';

/** Polling intervals for `expect.poll` on REST state: quick first, then calmer (teacher routes are polled no faster than every 500 ms by the helpers). */
export const POLL = { intervals: [250, 500, 1000] } as const;

/** Time limits of the acceptance cases, in milliseconds (plan F5): a level-1 run lasts at most 12 s, a level-2 run about 5 s, a training job about 1 s. */
export const WAIT = {
  level1Run: 20_000,
  level2Run: 25_000,
  job: 30_000,
  /** A live update that arrives by event (screen, teacher table). */
  live: 3_000,
} as const;

/**
 * Asserts that something does not change. The only place of the suite with a time window: it reads
 * with `expect.poll` (the intervals of {@link POLL}) and fails on the first read that differs from
 * the first one; it returns the value when `windowMs` has passed without a change. The window comes
 * from contract numbers (tick interval times steps left, the 10 s retry of the screen), never a bare sleep.
 *
 * @param read - reads the value; values are compared by their JSON text
 * @param windowMs - how long the value must stay the same
 * @returns the unchanged value
 */
export async function expectStable<T>(read: () => Promise<T>, windowMs: number): Promise<T> {
  const first = await read();
  const expected = JSON.stringify(first);
  const started = Date.now();
  const seen: { changedTo: string | null } = { changedTo: null };
  // Polls until the window is over ('stable') or a read differs from the first one ('changed').
  await expect
    .poll(
      async () => {
        const current = JSON.stringify(await read());
        if (current !== expected) {
          seen.changedTo = current;
          return 'changed';
        }
        return Date.now() - started >= windowMs ? 'stable' : 'waiting';
      },
      { intervals: [...POLL.intervals], timeout: windowMs + 5_000, message: `stable for ${String(windowMs)} ms` },
    )
    .not.toBe('waiting');
  if (seen.changedTo !== null) throw new Error(`value changed within ${String(windowMs)} ms: ${expected} -> ${seen.changedTo}`);
  return first;
}
