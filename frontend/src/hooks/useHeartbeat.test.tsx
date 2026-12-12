import { act, renderHook } from '@testing-library/react';
import type { ReactNode } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ConnectionProvider } from '@/context/ConnectionContext';
import { PlayerContext } from '@/context/PlayerContext';
import { sendHeartbeat } from '@/services/participantService';
import { aPlayerSnapshot, aProblem } from '@/test/playerBuilders';

import { useHeartbeat } from './useHeartbeat';

vi.mock('@/services/participantService');

const resync = vi.fn(() => Promise.resolve());
const refresh = vi.fn(() => Promise.resolve());
// the snapshot has sessionVersion 5 and stateVersion 7
const snapshot = aPlayerSnapshot();

const wrapper = ({ children }: { children: ReactNode }) => (
  <ConnectionProvider value={{ status: 'online', syncing: false, lastSyncAt: null, resync, noteVersions: () => undefined }}>
    <PlayerContext value={{ snapshot, liveAttempt: null, liveTraining: null, loading: false, error: null, dispatch: () => undefined, refresh }}>
      {children}
    </PlayerContext>
  </ConnectionProvider>
);

/** One heartbeat period, with the answer flushed. */
async function beat(ms = 15_000): Promise<void> {
  await act(async () => {
    await vi.advanceTimersByTimeAsync(ms);
  });
}

const answer = (sessionVersion: number, stateVersion: number) => ({ serverTime: '2026-12-10T09:00:00Z', sessionVersion, stateVersion });

beforeEach(() => {
  vi.useFakeTimers({ shouldAdvanceTime: true });
});

afterEach(() => {
  vi.useRealTimers();
});

describe('useHeartbeat', () => {
  // Red when the version test is `>=`: every equal answer would refetch the snapshot every 15 s.
  it('T30 beats every 15 s; a higher stateVersion or sessionVersion calls resync, an equal one does not; 401 calls refresh; a network error is ignored; no call after unmount', async () => {
    const { unmount } = renderHook(() => { useHeartbeat(); }, { wrapper });
    vi.mocked(sendHeartbeat).mockResolvedValue(answer(5, 7));

    await beat(14_000);
    expect(sendHeartbeat).not.toHaveBeenCalled();
    await beat(1_500);
    expect(sendHeartbeat).toHaveBeenCalledTimes(1);
    await beat();
    expect(sendHeartbeat).toHaveBeenCalledTimes(2);
    expect(resync).not.toHaveBeenCalled();

    vi.mocked(sendHeartbeat).mockResolvedValue(answer(5, 8));
    await beat();
    expect(resync).toHaveBeenCalledTimes(1);
    vi.mocked(sendHeartbeat).mockResolvedValue(answer(6, 7));
    await beat();
    expect(resync).toHaveBeenCalledTimes(2);

    vi.mocked(sendHeartbeat).mockRejectedValue(new Error('Network Error'));
    await beat();
    expect(resync).toHaveBeenCalledTimes(2);
    expect(refresh).not.toHaveBeenCalled();
    vi.mocked(sendHeartbeat).mockRejectedValue(aProblem(401, 'UNAUTHENTICATED'));
    await beat();
    expect(refresh).toHaveBeenCalledTimes(1);

    unmount();
    const calls = vi.mocked(sendHeartbeat).mock.calls.length;
    await beat(60_000);
    expect(sendHeartbeat).toHaveBeenCalledTimes(calls);
  });
});
