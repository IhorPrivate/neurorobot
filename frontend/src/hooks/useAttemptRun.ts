import { FEATURE } from '@/constants/features';
import type { LiveAttempt } from '@/context/PlayerContext';
import type { ApiProblem } from '@/services/httpClient';
import { notImplemented } from '@/utils/notImplemented';

/** Result of `useAttemptRun`. */
export interface UseAttemptRunResult {
  start: () => Promise<void>;
  /** The running attempt, fed by attempt events. */
  live: LiveAttempt | null;
  attemptsLeft: number;
  pending: boolean;
  error: ApiProblem | null;
}

/**
 * Starting and following a scored run.
 *
 * @returns `start`, the live attempt, the attempts left and the request state
 * @throws Error not implemented in the skeleton: feature/13-player-app
 */
export function useAttemptRun(): UseAttemptRunResult {
  return notImplemented(FEATURE.PLAYER_APP);
}
