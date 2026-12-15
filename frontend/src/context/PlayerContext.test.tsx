import { act, renderHook, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { getPlayerSnapshot } from '@/services/participantService';
import { fakeClients, lastFakeClient, resetFakeRealtime } from '@/test/fakes/fakeRealtime';
import { aPlayerSnapshot } from '@/test/playerBuilders';

import { PlayerProvider, usePlayerContext } from './PlayerContext';

vi.mock('@/services/participantService');
vi.mock('@/services/realtimeClient', async (importOriginal) => {
  const original = await importOriginal<Record<string, unknown>>();
  const fakes = await import('@/test/fakes/fakeRealtime');
  return { ...original, createRealtimeClient: fakes.createFakeRealtimeClient };
});

beforeEach(() => {
  resetFakeRealtime();
});

describe('PlayerContext', () => {
  // Red when `ConnectionProvider` is mounted without the role: no client is created, nothing is subscribed, no refetch follows.
  it('T40 the accessor throws outside the provider; the provider publishes the snapshot, the fake client subscribes the two destinations, then the snapshot is fetched again when online', async () => {
    // React reports the render error on the console as well; keep the test output clean.
    vi.spyOn(console, 'error').mockImplementation(() => undefined);
    expect(() => renderHook(() => usePlayerContext())).toThrow('usePlayerContext must be used inside PlayerProvider');

    const snapshot = aPlayerSnapshot();
    vi.mocked(getPlayerSnapshot).mockResolvedValue(snapshot);
    const { result } = renderHook(() => usePlayerContext(), { wrapper: PlayerProvider });
    expect(result.current).toMatchObject({ snapshot: null, liveAttempt: null, liveTraining: null, loading: true, error: null });
    expect(fakeClients).toHaveLength(0);

    await waitFor(() => {
      expect(result.current.snapshot).toEqual(snapshot);
    });
    expect(result.current.loading).toBe(false);
    await waitFor(() => {
      expect(fakeClients).toHaveLength(1);
    });
    expect(lastFakeClient().role).toBe('player');
    expect(lastFakeClient().destinations()).toEqual([`/topic/session.${snapshot.sessionId}`, '/user/queue/player']);
    expect(lastFakeClient().connectCalls).toBe(1);
    expect(getPlayerSnapshot).toHaveBeenCalledTimes(1);

    vi.mocked(getPlayerSnapshot).mockResolvedValue(aPlayerSnapshot({ walletBalance: 160, version: 9 }));
    act(() => {
      lastFakeClient().setStatus('online');
    });

    await waitFor(() => {
      expect(result.current.snapshot?.walletBalance).toBe(160);
    });
    expect(getPlayerSnapshot).toHaveBeenCalledTimes(2);
    expect(result.current.snapshot?.version).toBe(9);
  });
});
