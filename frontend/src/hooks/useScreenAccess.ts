import { FEATURE } from '@/constants/features';
import type { ApiProblem } from '@/services/httpClient';
import { notImplemented } from '@/utils/notImplemented';

/** Result of `useScreenAccess`. */
export interface UseScreenAccessResult {
  /** False until the screen token was exchanged for the cookie. */
  authorised: boolean;
  error: ApiProblem | null;
}

/**
 * Reads `#token=` once, exchanges it for the screen cookie and removes it from the address bar.
 *
 * @param sessionId - id of the session
 * @returns whether the projector is authorised, and the error of a refused token
 * @throws Error not implemented in the skeleton: feature/15-screen-app
 */
export function useScreenAccess(sessionId: string): UseScreenAccessResult {
  return notImplemented(FEATURE.SCREEN_APP, sessionId);
}
