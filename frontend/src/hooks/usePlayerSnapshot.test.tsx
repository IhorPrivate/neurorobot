import { act, renderHook, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { getPlayerSnapshot } from '@/services/participantService';
import { aPlayerSnapshot, aProblem } from '@/test/playerBuilders';

import { usePlayerSnapshot } from './usePlayerSnapshot';

vi.mock('@/services/participantService');

/** Moves the fake clock inside `act`, so the state set by the timers is rendered. */
async function tick(ms: number): Promise<void> {
  await act(async () => {
    await vi.advanceTimersByTimeAsync(ms);
  });
}

beforeEach(() => {
  vi.useFakeTimers({ shouldAdvanceTime: true });
});

afterEach(() => {
  vi.useRealTimers();
});

describe('usePlayerSnapshot', () => {
  // Red when the mount fetch is skipped: the pupil would sit on the loading text forever.
  it('T17 fetches the snapshot on mount (snapshot filled, loading false) and fetches again on refresh()', async () => {
    const first = aPlayerSnapshot({ walletBalance: 100 });
    vi.mocked(getPlayerSnapshot).mockResolvedValueOnce(first).mockResolvedValueOnce(aPlayerSnapshot({ walletBalance: 130, version: 8 }));

    const { result } = renderHook(() => usePlayerSnapshot());
    expect(result.current.snapshot).toBeNull();
    expect(result.current.loading).toBe(true);
    await waitFor(() => {
      expect(result.current.snapshot).toEqual(first);
    });
    expect(result.current.loading).toBe(false);
    expect(result.current.error).toBeNull();

    await act(async () => {
      await result.current.refresh();
    });

    expect(getPlayerSnapshot).toHaveBeenCalledTimes(2);
    expect(result.current.snapshot?.walletBalance).toBe(130);
    expect(result.current.snapshot?.version).toBe(8);
  });

  // Red when a 401 is retried like a network error: the join page redirect would flicker against retries.
  it('T18 retries a network failure after 1 s then 2 s; a 401 keeps error.status 401 and never retries', async () => {
    vi.mocked(getPlayerSnapshot).mockRejectedValue(new Error('Network Error'));
    const { result, unmount } = renderHook(() => usePlayerSnapshot());

    await tick(10);
    expect(getPlayerSnapshot).toHaveBeenCalledTimes(1);
    expect(result.current.error).toBeNull();
    expect(result.current.loading).toBe(false);
    await tick(900);
    expect(getPlayerSnapshot).toHaveBeenCalledTimes(1);
    await tick(200);
    expect(getPlayerSnapshot).toHaveBeenCalledTimes(2);
    await tick(1700);
    expect(getPlayerSnapshot).toHaveBeenCalledTimes(2);
    await tick(200);
    expect(getPlayerSnapshot).toHaveBeenCalledTimes(3);
    unmount();

    vi.mocked(getPlayerSnapshot).mockReset().mockRejectedValue(aProblem(401, 'UNAUTHENTICATED'));
    const unauthorised = renderHook(() => usePlayerSnapshot());
    await tick(10);
    expect(unauthorised.result.current.error?.status).toBe(401);
    await tick(120_000);
    expect(getPlayerSnapshot).toHaveBeenCalledTimes(1);
    expect(unauthorised.result.current.error?.status).toBe(401);
  });
});
