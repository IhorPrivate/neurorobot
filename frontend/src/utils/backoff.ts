/** Longest wait between two automatic retries, in milliseconds. */
const MAX_DELAY_MS = 15_000;
/** First wait, in milliseconds. */
const FIRST_DELAY_MS = 1_000;

/**
 * Wait before the next automatic retry: doubles with every failure, at most 15 s.
 *
 * @param failures - how many attempts failed in a row so far (0 for the first retry)
 * @returns delay in milliseconds, `min(1000 * 2^failures, 15000)`
 */
export function backoffDelay(failures: number): number {
  return Math.min(FIRST_DELAY_MS * 2 ** Math.max(0, failures), MAX_DELAY_MS);
}
