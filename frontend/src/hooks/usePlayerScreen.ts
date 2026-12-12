import { usePlayerContext } from '@/context/PlayerContext';
import { selectPlayerScreen, type UsePlayerScreenResult } from '@/utils/playerScreen';

export type { PlayerScreen, UsePlayerScreenResult } from '@/utils/playerScreen';

/**
 * Which view the play page shows, derived from the snapshot.
 *
 * @returns the screen and the pause flag
 */
export function usePlayerScreen(): UsePlayerScreenResult {
  return selectPlayerScreen(usePlayerContext().snapshot);
}
