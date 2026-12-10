import { FEATURE } from '@/constants/features';
import type { ApiProblem } from '@/services/httpClient';
import { notImplemented } from '@/utils/notImplemented';

/** Result of `useRecover`. */
export interface UseRecoverResult {
  recover: (sessionCode: string, recoveryCode: string) => Promise<void>;
  recovering: boolean;
  error: ApiProblem | null;
}

/**
 * Returns to an existing participant with the recovery code.
 *
 * @returns `recover` and its request state
 * @throws Error not implemented in the skeleton: feature/13-player-app
 */
export function useRecover(): UseRecoverResult {
  return notImplemented(FEATURE.PLAYER_APP);
}
