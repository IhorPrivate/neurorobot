import { useCallback, useRef, useState } from 'react';

import { type ApiProblem, isApiProblem } from '@/services/httpClient';
import { recoverParticipant } from '@/services/participantService';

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
  const busy = useRef(false);

  const recover = useCallback(async (sessionCode: string, recoveryCode: string): Promise<void> => {
    if (busy.current) return;
    busy.current = true;
    setRecovering(true);
    setError(null);
    try {
      await recoverParticipant({ sessionCode, recoveryCode });
    } catch (caught: unknown) {
      if (isApiProblem(caught)) setError(caught);
      throw caught;
    } finally {
      busy.current = false;
      setRecovering(false);
    }
  }, []);

  return { recover, recovering, error };
}
