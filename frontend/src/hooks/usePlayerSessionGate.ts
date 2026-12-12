import { useHeartbeat } from '@/hooks/useHeartbeat';
import { usePlayerContext } from '@/context/PlayerContext';

/** Result of `usePlayerSessionGate`. */
export interface UsePlayerSessionGateResult {
  /** True when the snapshot request answered 401: the pupil has no session and goes to the join page. */
  unauthorised: boolean;
}

/**
 * Guards the pages that need a participant: runs the heartbeat and reports a missing session.
 *
 * @returns whether to redirect to the join page
 */
export function usePlayerSessionGate(): UsePlayerSessionGateResult {
  const { error } = usePlayerContext();
  useHeartbeat();
  return { unauthorised: error?.status === 401 };
}
