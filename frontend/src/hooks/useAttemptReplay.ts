import { FEATURE } from '@/constants/features';
import type { ApiProblem } from '@/services/httpClient';
import type { AttemptReplay } from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/** Result of `useAttemptReplay`. */
export interface UseAttemptReplayResult {
  replay: AttemptReplay | null;
  loading: boolean;
  error: ApiProblem | null;
}

/**
 * Replay of one own attempt.
 *
 * @param attemptId - id of the attempt
 * @returns the replay and its request state
 * @throws Error not implemented in the skeleton: feature/13-player-app
 */
export function useAttemptReplay(attemptId: string): UseAttemptReplayResult {
  return notImplemented(FEATURE.PLAYER_APP, attemptId);
}
