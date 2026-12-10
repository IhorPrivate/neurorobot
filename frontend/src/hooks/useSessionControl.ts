import { FEATURE } from '@/constants/features';
import type { ApiProblem } from '@/services/httpClient';
import type { ScreenTokenResponse } from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/** Result of `useSessionControl`. */
export interface UseSessionControlResult {
  start: () => Promise<void>;
  pause: (message?: string) => Promise<void>;
  resume: () => Promise<void>;
  unlock: () => Promise<void>;
  finish: () => Promise<void>;
  cancel: () => Promise<void>;
  rotateScreen: () => Promise<ScreenTokenResponse>;
  pending: boolean;
  error: ApiProblem | null;
}

/**
 * Teacher commands of one session.
 *
 * @param sessionId - id of the session
 * @returns the commands and their request state
 * @throws Error not implemented in the skeleton: feature/14-admin-app
 */
export function useSessionControl(sessionId: string): UseSessionControlResult {
  return notImplemented(FEATURE.ADMIN_APP, sessionId);
}
