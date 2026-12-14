import { renderHook } from '@testing-library/react';
import type { ReactNode } from 'react';
import { describe, expect, it } from 'vitest';

import { LOCK } from '@/constants/playerTexts';
import { ConnectionProvider } from '@/context/ConnectionContext';
import { PlayerContext } from '@/context/PlayerContext';
import type { ConnectionStatus } from '@/services/realtimeClient';
import { aPlayerSnapshot } from '@/test/playerBuilders';
import { aSession } from '@/test/uiKitBuilders';
import type { PlayerSnapshot } from '@/types';

import { useControlLock } from './useControlLock';

/** The lock for a connection status and a snapshot. */
function lockFor(status: ConnectionStatus, snapshot: PlayerSnapshot | null) {
  const wrapper = ({ children }: { children: ReactNode }) => (
    <ConnectionProvider value={{ status, syncing: false, lastSyncAt: null, resync: () => Promise.resolve(), noteVersions: () => undefined }}>
      <PlayerContext value={{ snapshot, liveAttempt: null, liveTraining: null, loading: false, error: null, dispatch: () => undefined, refresh: () => Promise.resolve() }}>
        {children}
      </PlayerContext>
    </ConnectionProvider>
  );
  return renderHook(() => useControlLock(), { wrapper }).result.current;
}

describe('useControlLock', () => {
  // Red when `connecting` locks the controls: a pupil on a slow socket could not act although REST works.
  it('T28 paused, offline, reconnecting and no snapshot lock with their texts; connecting and online do not', () => {
    const snapshot = aPlayerSnapshot();
    const paused = aPlayerSnapshot({ session: { ...aSession(5), paused: true } });

    expect(lockFor('online', paused)).toEqual({ locked: true, reason: LOCK.PAUSED });
    expect(lockFor('offline', snapshot)).toEqual({ locked: true, reason: LOCK.OFFLINE });
    expect(lockFor('reconnecting', snapshot)).toEqual({ locked: true, reason: LOCK.RECONNECTING });
    expect(lockFor('online', null)).toEqual({ locked: true, reason: LOCK.LOADING });
    expect(lockFor('connecting', snapshot)).toEqual({ locked: false, reason: null });
    expect(lockFor('online', snapshot)).toEqual({ locked: false, reason: null });
    expect(lockFor('idle', snapshot)).toEqual({ locked: false, reason: null });
    // the pause is named before the lost connection
    expect(lockFor('offline', paused).reason).toBe(LOCK.PAUSED);
  });
});
