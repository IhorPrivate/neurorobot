import { FEATURE } from '@/constants/features';
import type { AttemptDto } from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/** Result of `useAttemptHistory`. */
export interface UseAttemptHistoryResult {
  attempts: AttemptDto[];
  loading: boolean;
}

/**
 * Own scored attempts.
 *
 * @param stage - one stage; both stages when omitted
 * @returns the attempts and their loading state
 * @throws Error not implemented in the skeleton: feature/13-player-app
 */
export function useAttemptHistory(stage?: 1 | 2): UseAttemptHistoryResult {
  return notImplemented(FEATURE.PLAYER_APP, stage);
}
