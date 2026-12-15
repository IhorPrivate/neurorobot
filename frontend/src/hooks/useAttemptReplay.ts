import { useEffect, useState } from 'react';

import { getAttemptReplay } from '@/services/attemptService';
import { type ApiProblem, isApiProblem } from '@/services/httpClient';
import type { AttemptReplay } from '@/types';

/** Result of `useAttemptReplay`. */
export interface UseAttemptReplayResult {
  replay: AttemptReplay | null;
  loading: boolean;
  error: ApiProblem | null;
}

interface Settled {
  id: string;
  replay: AttemptReplay | null;
  error: ApiProblem | null;
}

/**
 * Replay of one own attempt.
 *
 * @param attemptId - id of the attempt; an empty id fetches nothing
 * @returns the replay and its request state; `error` is null for a network error
 */
export function useAttemptReplay(attemptId: string): UseAttemptReplayResult {
  const [settled, setSettled] = useState<Settled | null>(null);

  useEffect(() => {
    if (attemptId === '') return undefined;
    let cancelled = false;
    void getAttemptReplay(attemptId).then(
      (replay) => {
        if (!cancelled) setSettled({ id: attemptId, replay, error: null });
      },
      (reason: unknown) => {
        if (!cancelled) setSettled({ id: attemptId, replay: null, error: isApiProblem(reason) ? reason : null });
      },
    );
    return () => {
      cancelled = true;
    };
  }, [attemptId]);

  const current = settled !== null && settled.id === attemptId ? settled : null;
  return {
    replay: current?.replay ?? null,
    loading: attemptId !== '' && current === null,
    error: current?.error ?? null,
  };
}
