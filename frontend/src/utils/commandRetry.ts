/** Waits before the first and the second automatic resend after a network error. */
export const RETRY_DELAYS_MS: readonly number[] = [1000, 3000];

/**
 * Waits `ms` milliseconds: the one place a resend delay of the teacher's commands is spent.
 *
 * @param ms - the delay
 */
export function delay(ms: number): Promise<void> {
  return new Promise((resolve) => {
    setTimeout(resolve, ms);
  });
}

/** The identity of one user intent, kept while the same input is retried. */
export interface KeptIntent {
  /** `JSON.stringify` of the input the intent belongs to. */
  inputKey: string;
  commandId: string;
  /** Null for a command without a state version (join). */
  expectedStateVersion: number | null;
}

/**
 * The intent to send for `inputKey`: the kept one when its input is equal (same `commandId`, so the
 * server answers a duplicate with the first result), else a fresh one.
 *
 * @param kept - intent kept after a failed send, or null
 * @param inputKey - serialised input of this run
 * @param fresh - creates a new command id and version; called only when nothing is reused
 */
export function intentFor(
  kept: KeptIntent | null,
  inputKey: string,
  fresh: () => Omit<KeptIntent, 'inputKey'>,
): KeptIntent {
  if (kept?.inputKey === inputKey) return kept;
  return { inputKey, ...fresh() };
}

/**
 * Whether a failed send may be repeated with the same envelope: only when no answer arrived.
 *
 * @param error - the caught value
 * @returns false for a problem-details answer (`ApiProblem`) and for a cancelled request
 */
export function isRetryable(error: unknown): boolean {
  if (!(error instanceof Error)) return true;
  return error.name !== 'ApiProblem' && error.name !== 'CanceledError' && error.name !== 'AbortError';
}
