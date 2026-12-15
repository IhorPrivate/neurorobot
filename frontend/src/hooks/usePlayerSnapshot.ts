import { useCallback, useEffect, useMemo, useReducer, useRef, useState } from 'react';

import type { PlayerContextValue } from '@/context/PlayerContext';
import { getPlayerSnapshot } from '@/services/participantService';
import { type ApiProblem, isApiProblem } from '@/services/httpClient';
import { backoffDelay } from '@/utils/backoff';
import { INITIAL_PLAYER_STATE, playerReducer } from '@/utils/playerReducer';

/** HTTP status of a missing or expired player cookie. */
const UNAUTHORISED = 401;

/**
 * The provider logic of `PlayerContext`: the first fetch, the reducer and a retry with back-off.
 * The realtime subscription is opened by the `ConnectionProvider` that `PlayerProvider` mounts.
 *
 * @returns the value `PlayerProvider` publishes
 */
export function usePlayerSnapshot(): PlayerContextValue {
  const [state, dispatch] = useReducer(playerReducer, INITIAL_PLAYER_STATE);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<ApiProblem | null>(null);
  const alive = useRef(false);
  const failures = useRef(0);
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const again = useRef<() => Promise<void>>(() => Promise.resolve());

  const load = useCallback(async (): Promise<void> => {
    if (timer.current !== null) clearTimeout(timer.current);
    timer.current = null;
    try {
      const snapshot = await getPlayerSnapshot();
      if (!alive.current) return;
      failures.current = 0;
      dispatch({ type: 'snapshot/loaded', snapshot });
      setError(null);
      setLoading(false);
    } catch (caught: unknown) {
      if (!alive.current) return;
      const problem = isApiProblem(caught) ? caught : null;
      setError(problem);
      setLoading(false);
      if (problem?.status === UNAUTHORISED) return;
      timer.current = setTimeout(() => {
        void again.current();
      }, backoffDelay(failures.current));
      failures.current += 1;
    }
  }, []);

  const refresh = useCallback((): Promise<void> => {
    setLoading(true);
    return load();
  }, [load]);

  useEffect(() => {
    again.current = load;
  }, [load]);

  useEffect(() => {
    alive.current = true;
    // Started from a timer so that no state is set while the effect runs.
    timer.current = setTimeout(() => {
      void load();
    }, 0);
    return () => {
      alive.current = false;
      if (timer.current !== null) clearTimeout(timer.current);
    };
  }, [load]);

  const { snapshot, liveAttempt, liveTraining } = state;
  return useMemo(
    () => ({ snapshot, liveAttempt, liveTraining, loading, error, dispatch, refresh }),
    [snapshot, liveAttempt, liveTraining, loading, error, refresh],
  );
}
