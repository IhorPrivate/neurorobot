import { useCallback, useRef, useState } from 'react';

import { type ApiProblem, isApiProblem } from '@/services/httpClient';
import { getPlayerSnapshot, recoverParticipant } from '@/services/participantService';

const UNAUTHORISED = 401;

async function hasParticipant(): Promise<boolean> {
  try {
    await getPlayerSnapshot();
    return true;
  } catch {
    return false;
  }
}

/** Result of `useRecover`. */
export interface UseRecoverResult {
  /** Rejects with the `ApiProblem` (or the network error) once `error` is set. */
  recover: (sessionCode: string, recoveryCode: string) => Promise<void>;
  recovering: boolean;
  /** Null for a network error. */
  error: ApiProblem | null;
}

/**
 * Returns to an existing participant with the recovery code.
 *
 * @returns `recover` and its request state
 */
export function useRecover(): UseRecoverResult {
  const [recovering, setRecovering] = useState(false);
  const [error, setError] = useState<ApiProblem | null>(null);
  const running = useRef<Promise<void> | null>(null);

  const recover = useCallback((sessionCode: string, recoveryCode: string): Promise<void> => {
    // A second call while one runs shares its outcome, so nobody navigates before the cookie is set (R1-11).
    if (running.current !== null) return running.current;
    const once = async (): Promise<void> => {
      setRecovering(true);
      setError(null);
      try {
        await recoverParticipant({ sessionCode, recoveryCode });
      } catch (caught: unknown) {
        // A concurrent recovery answers 401 although the other one set the cookie (note of 07): look once.
        if (isApiProblem(caught) && caught.status === UNAUTHORISED && (await hasParticipant())) return;
        if (isApiProblem(caught)) setError(caught);
        throw caught;
      } finally {
        running.current = null;
        setRecovering(false);
      }
    };
    running.current = once();
    return running.current;
  }, []);

  return { recover, recovering, error };
}
