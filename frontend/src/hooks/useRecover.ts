import { useCallback, useEffect, useRef, useState } from 'react';

import { type ApiProblem, isApiProblem } from '@/services/httpClient';
import { getPlayerSnapshot, recoverParticipant } from '@/services/participantService';

const UNAUTHORISED = 401;

/** The participant the cookie names now, or null (no cookie, an expired one, any failure). */
async function currentParticipant(): Promise<string | null> {
  try {
    return (await getPlayerSnapshot()).participantId;
  } catch {
    return null;
  }
}

/** True when the cookie now names a participant other than the one it named when the page opened. */
async function switchedParticipant(earlier: Promise<string | null> | null): Promise<boolean> {
  const [was, now] = await Promise.all([earlier, currentParticipant()]);
  return now !== null && now !== was;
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
  // Who the cookie named when the page opened, read once (as the join page does), so a refused code
  // is not mistaken for the concurrent case below (FF-1).
  const before = useRef<Promise<string | null> | null>(null);

  useEffect(() => {
    before.current = currentParticipant();
  }, []);

  const recover = useCallback((sessionCode: string, recoveryCode: string): Promise<void> => {
    // A second call while one runs shares its outcome, so nobody navigates before the cookie is set (R1-11).
    if (running.current !== null) return running.current;
    const once = async (): Promise<void> => {
      setRecovering(true);
      setError(null);
      try {
        await recoverParticipant({ sessionCode, recoveryCode });
      } catch (caught: unknown) {
        // A concurrent recovery answers 401 although the other one set the cookie (note of 07): look once,
        // and accept only a participant the cookie did not name before; a wrong code with a live cookie
        // keeps the error (FF-1).
        if (isApiProblem(caught) && caught.status === UNAUTHORISED && (await switchedParticipant(before.current))) return;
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
