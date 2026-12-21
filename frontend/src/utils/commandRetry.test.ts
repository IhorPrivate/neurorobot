import { afterEach, describe, expect, it, vi } from 'vitest';

import { aProblem } from '@/test/playerBuilders';

import { delay, intentFor, isRetryable, RETRY_DELAYS_MS } from './commandRetry';

afterEach(() => {
  vi.useRealTimers();
});

describe('commandRetry', () => {
  // Red when `delay` resolves at once or earlier than asked.
  it('F32 delay resolves after the given milliseconds and not before', async () => {
    vi.useFakeTimers();
    const done = vi.fn();
    void delay(500).then(done);
    await vi.advanceTimersByTimeAsync(499);
    expect(done).not.toHaveBeenCalled();
    await vi.advanceTimersByTimeAsync(1);
    expect(done).toHaveBeenCalledTimes(1);
  });

  // Red when the keys are compared by reference: an equal input would get a new commandId (a double purchase).
  it('T14 intentFor reuses the kept intent for an equal input key and makes a fresh one otherwise; isRetryable is false for an ApiProblem and a cancelled request, true for a network error', () => {
    const kept = { inputKey: JSON.stringify({ a: 1 }), commandId: 'c1', expectedStateVersion: 7 };
    const fresh = vi.fn(() => ({ commandId: 'c2', expectedStateVersion: 8 }));

    expect(intentFor(kept, JSON.stringify({ a: 1 }), fresh)).toBe(kept);
    expect(fresh).not.toHaveBeenCalled();
    expect(intentFor(kept, JSON.stringify({ a: 2 }), fresh)).toEqual({ inputKey: '{"a":2}', commandId: 'c2', expectedStateVersion: 8 });
    expect(intentFor(null, 'x', fresh)).toMatchObject({ inputKey: 'x', commandId: 'c2' });

    expect(isRetryable(aProblem(409, 'STATE_VERSION_CONFLICT'))).toBe(false);
    expect(isRetryable(Object.assign(new Error('canceled'), { name: 'CanceledError' }))).toBe(false);
    expect(isRetryable(Object.assign(new Error('aborted'), { name: 'AbortError' }))).toBe(false);
    expect(isRetryable(Object.assign(new Error('Network Error'), { name: 'AxiosError' }))).toBe(true);
    expect(isRetryable(new TypeError('Failed to fetch'))).toBe(true);
    expect(isRetryable('boom')).toBe(true);
    expect(RETRY_DELAYS_MS).toEqual([1000, 3000]);
  });
});
