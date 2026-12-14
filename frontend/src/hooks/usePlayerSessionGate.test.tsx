import { act, renderHook } from '@testing-library/react';
import type { ReactNode } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ConnectionProvider } from '@/context/ConnectionContext';
import { PlayerContext } from '@/context/PlayerContext';
import { sendHeartbeat } from '@/services/participantService';
import { aPlayerSnapshot, aTrainingJob } from '@/test/playerBuilders';
import type { PlayerSnapshot } from '@/types';

import { usePlayerSessionGate } from './usePlayerSessionGate';

vi.mock('@/services/participantService');

const resync = vi.fn(() => Promise.resolve());
const RUNNING_ATTEMPT = { id: '22222222-2222-4222-8222-222222222222', stageNo: 1, attemptNo: 1 } as PlayerSnapshot['activeAttempt'];

beforeEach(() => {
  vi.mocked(sendHeartbeat).mockResolvedValue({ serverTime: '2026-12-10T09:00:00Z', sessionVersion: 5, stateVersion: 7 });
});

afterEach(() => {
  resync.mockClear();
});

describe('usePlayerSessionGate', () => {
  // Red when `resync` is called whenever the snapshot changes: every event would cost a GET, or the effect would loop.
  it('T129 a set -> null transition of activeAttempt or activeTraining calls resync once; a snapshot without a run on mount and further renders with null call nothing', () => {
    const idle = aPlayerSnapshot();
    const withAttempt = aPlayerSnapshot({ activeAttempt: RUNNING_ATTEMPT });
    const withJob = aPlayerSnapshot({ activeTraining: aTrainingJob() });
    let current = idle;
    const view = renderHook(() => usePlayerSessionGate(), {
      wrapper: ({ children }: { children: ReactNode }) => (
        <ConnectionProvider value={{ status: 'online', syncing: false, lastSyncAt: null, resync, noteVersions: () => undefined }}>
          <PlayerContext
            value={{ snapshot: current, liveAttempt: null, liveTraining: null, loading: false, error: null, dispatch: () => undefined, refresh: () => Promise.resolve() }}
          >
            {children}
          </PlayerContext>
        </ConnectionProvider>
      ),
    });
    const show = (next: PlayerSnapshot): void => {
      current = next;
      act(() => {
        view.rerender();
      });
    };
    expect(resync).not.toHaveBeenCalled();

    show(aPlayerSnapshot({ version: 8 }));
    expect(resync).not.toHaveBeenCalled();

    show(withAttempt);
    expect(resync).not.toHaveBeenCalled();
    show(aPlayerSnapshot({ version: 9 }));
    expect(resync).toHaveBeenCalledTimes(1);
    show(aPlayerSnapshot({ version: 10 }));
    expect(resync).toHaveBeenCalledTimes(1);

    show(withJob);
    expect(resync).toHaveBeenCalledTimes(1);
    show(aPlayerSnapshot({ version: 11 }));
    expect(resync).toHaveBeenCalledTimes(2);
  });
});
