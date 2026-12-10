import { FEATURE } from '@/constants/features';
import { notImplemented } from '@/utils/notImplemented';

/** Result of `useStageComplete`. */
export interface UseStageCompleteResult {
  complete: () => Promise<void>;
  pending: boolean;
}

/**
 * Declares the current stage done (not reversible).
 *
 * @returns the command and its pending state
 * @throws Error not implemented in the skeleton: feature/13-player-app
 */
export function useStageComplete(): UseStageCompleteResult {
  return notImplemented(FEATURE.PLAYER_APP);
}
