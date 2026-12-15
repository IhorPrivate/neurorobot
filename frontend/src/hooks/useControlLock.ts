import { useMemo } from 'react';

import { LOCK } from '@/constants/playerTexts';
import { useConnectionStatus } from '@/hooks/useConnectionStatus';
import { usePlayerContext } from '@/context/PlayerContext';
import { type ControlLock, isPaused } from '@/utils/playerGuards';

export type { ControlLock } from '@/utils/playerGuards';

/**
 * Locks every control that changes state while the teacher's pause is on, the connection is lost
 * or nothing is loaded. `connecting` and `idle` do not lock: REST works without a socket.
 *
 * @returns the lock and its reason for the pupil
 */
export function useControlLock(): ControlLock {
  const { snapshot } = usePlayerContext();
  const { status } = useConnectionStatus();
  const paused = isPaused(snapshot);
  const loaded = snapshot !== null;
  return useMemo<ControlLock>(() => {
    if (paused) return { locked: true, reason: LOCK.PAUSED };
    if (status === 'offline') return { locked: true, reason: LOCK.OFFLINE };
    if (status === 'reconnecting') return { locked: true, reason: LOCK.RECONNECTING };
    if (!loaded) return { locked: true, reason: LOCK.LOADING };
    return { locked: false, reason: null };
  }, [paused, status, loaded]);
}
