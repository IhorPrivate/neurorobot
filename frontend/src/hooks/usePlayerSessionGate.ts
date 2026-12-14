import { useEffect, useRef } from 'react';

import { useConnectionStatus } from '@/hooks/useConnectionStatus';
import { useHeartbeat } from '@/hooks/useHeartbeat';
import { usePlayerContext } from '@/context/PlayerContext';

/** Result of `usePlayerSessionGate`. */
export interface UsePlayerSessionGateResult {
  /** True when the snapshot request answered 401: the pupil has no session and goes to the join page. */
  unauthorised: boolean;
}

/**
 * Guards the pages that need a participant: runs the heartbeat and reports a missing session.
 * When the running attempt or training job ends (`attempt.finished`, `training.finished`), the
 * snapshot is read once more: `permissions` exist only there, and the ones of the last read still
 * deny everything with `ATTEMPT_RUNNING` / `TRAINING_ACTIVE` (review 1, R1-01).
 *
 * @returns whether to redirect to the join page
 */
export function usePlayerSessionGate(): UsePlayerSessionGateResult {
  const { error, snapshot } = usePlayerContext();
  const { resync } = useConnectionStatus();
  useHeartbeat();

  const attemptId = snapshot?.activeAttempt?.id ?? null;
  const jobId = snapshot?.activeTraining?.id ?? null;
  const seen = useRef({ attemptId, jobId });
  useEffect(() => {
    const before = seen.current;
    seen.current = { attemptId, jobId };
    const attemptEnded = before.attemptId !== null && attemptId === null;
    const jobEnded = before.jobId !== null && jobId === null;
    if (attemptEnded || jobEnded) void resync();
  }, [attemptId, jobId, resync]);

  return { unauthorised: error?.status === 401 };
}
