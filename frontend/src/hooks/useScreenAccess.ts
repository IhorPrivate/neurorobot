import { useEffect, useRef, useState } from 'react';
import { useLocation, useNavigate } from 'react-router';

import { type ApiProblem, isApiProblem } from '@/services/httpClient';
import { getScreenSession, openScreenAccess } from '@/services/screenService';
import { accessRetryDelayMs, isFatalScreenStatus, readScreenToken } from '@/utils/screenView';

/** Result of `useScreenAccess`. */
export interface UseScreenAccessResult {
  /** False until the screen token was exchanged for the cookie. */
  authorised: boolean;
  error: ApiProblem | null;
}

/** State of the exchange. */
type Access = { kind: 'pending' } | { kind: 'open' } | { kind: 'refused'; problem: ApiProblem };

/**
 * Reads `#token=` once, exchanges it for the screen cookie and removes it from the address bar.
 * Without a token (a reload) the cookie is probed with `getScreenSession`. A refusal (400, 401,
 * 403, 404) is final; anything else is retried with growing delays until unmount.
 *
 * @param sessionId - id of the session
 * @returns whether the projector is authorised, and the error of a refused token
 */
export function useScreenAccess(sessionId: string): UseScreenAccessResult {
  const location = useLocation();
  const navigate = useNavigate();
  const [initial] = useState(() => ({
    token: readScreenToken(location.hash),
    hasHash: location.hash !== '',
    pathname: location.pathname,
    search: location.search,
  }));
  const [access, setAccess] = useState<Access>({ kind: 'pending' });
  const navigateRef = useRef(navigate);

  useEffect(() => {
    navigateRef.current = navigate;
  });

  // Replace, not push: the history entry that holds the token is overwritten. Runs before the exchange.
  useEffect(() => {
    if (initial.hasHash) void navigateRef.current({ pathname: initial.pathname, search: initial.search }, { replace: true });
  }, [initial]);

  useEffect(() => {
    let cancelled = false;
    let timer: ReturnType<typeof setTimeout> | undefined;
    let failures = 0;

    const attempt = async (): Promise<void> => {
      try {
        if (initial.token === null) await getScreenSession(sessionId);
        else await openScreenAccess(sessionId, { token: initial.token });
        if (!cancelled) setAccess({ kind: 'open' });
      } catch (error: unknown) {
        if (cancelled) return;
        if (isApiProblem(error) && isFatalScreenStatus(error.status)) {
          setAccess({ kind: 'refused', problem: error });
          return;
        }
        failures += 1;
        const retryAfter = isApiProblem(error) ? (error.problem.retryAfterSeconds ?? null) : null;
        timer = setTimeout(() => void attempt(), accessRetryDelayMs(failures, retryAfter));
      }
    };

    void attempt();
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [sessionId, initial]);

  return { authorised: access.kind === 'open', error: access.kind === 'refused' ? access.problem : null };
}
