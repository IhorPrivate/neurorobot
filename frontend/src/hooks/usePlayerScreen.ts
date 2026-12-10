import { FEATURE } from '@/constants/features';
import { notImplemented } from '@/utils/notImplemented';

/** The view the play page shows. */
export type PlayerScreen = 'lobby' | 'architect' | 'trainer' | 'waiting' | 'final';

/** Result of `usePlayerScreen`. */
export interface UsePlayerScreenResult {
  screen: PlayerScreen;
  /** True while the teacher's pause is in force. */
  paused: boolean;
}

/**
 * Which view the play page shows, derived from the snapshot.
 *
 * @returns the screen and the pause flag
 * @throws Error not implemented in the skeleton: feature/13-player-app
 */
export function usePlayerScreen(): UsePlayerScreenResult {
  return notImplemented(FEATURE.PLAYER_APP);
}
