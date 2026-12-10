import { FEATURE } from '@/constants/features';
import { notImplemented } from '@/utils/notImplemented';

/** Result of `useReady`. */
export interface UseReadyResult {
  ready: boolean;
  setReady: (ready: boolean) => Promise<void>;
  pending: boolean;
}

/**
 * Readiness toggle of the lobby.
 *
 * @returns the current flag, the command and its pending state
 * @throws Error not implemented in the skeleton: feature/13-player-app
 */
export function useReady(): UseReadyResult {
  return notImplemented(FEATURE.PLAYER_APP);
}
