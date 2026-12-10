import { FEATURE } from '@/constants/features';
import type { PlayerContextValue } from '@/context/PlayerContext';
import { notImplemented } from '@/utils/notImplemented';

/**
 * The provider logic of `PlayerContext`: initial fetch, realtime subscription, reducer.
 *
 * @returns the value `PlayerProvider` publishes
 * @throws Error not implemented in the skeleton: feature/13-player-app
 */
export function usePlayerSnapshot(): PlayerContextValue {
  return notImplemented(FEATURE.PLAYER_APP);
}
