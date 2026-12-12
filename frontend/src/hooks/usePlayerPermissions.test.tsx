import { renderHook } from '@testing-library/react';
import type { ReactNode } from 'react';
import { describe, expect, it } from 'vitest';

import { PlayerContext } from '@/context/PlayerContext';
import { aPermissions, aPlayerSnapshot } from '@/test/playerBuilders';
import type { PlayerSnapshot } from '@/types';

import { usePlayerPermissions } from './usePlayerPermissions';

/** The permissions the hook reads for a snapshot. */
function permissionsOf(snapshot: PlayerSnapshot | null) {
  const wrapper = ({ children }: { children: ReactNode }) => (
    <PlayerContext value={{ snapshot, liveAttempt: null, liveTraining: null, loading: false, error: null, dispatch: () => undefined, refresh: () => Promise.resolve() }}>
      {children}
    </PlayerContext>
  );
  return renderHook(() => usePlayerPermissions(), { wrapper }).result.current;
}

describe('usePlayerPermissions', () => {
  // Red when everything is allowed while loading: a pupil could press a control before the server's answer exists.
  it('T29 returns the permissions of the snapshot; all denied with reason null while loading', () => {
    const denied = aPermissions({ canTrain: { allowed: false, reason: 'TRAINING_ACTIVE' } });

    expect(permissionsOf(aPlayerSnapshot({ permissions: denied }))).toEqual(denied);
    const loading = permissionsOf(null);
    expect(Object.values(loading)).toHaveLength(5);
    for (const permission of Object.values(loading)) expect(permission).toEqual({ allowed: false, reason: null });
  });
});
