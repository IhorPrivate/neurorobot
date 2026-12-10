import { FEATURE } from '@/constants/features';
import type { ApiProblem } from '@/services/httpClient';
import type { ModelDiffResponse } from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/** Result of `useModelDiff`. */
export interface UseModelDiffResult {
  diff: ModelDiffResponse | null;
  loading: boolean;
  error: ApiProblem | null;
}

/**
 * Before and after between two own model versions.
 *
 * @param from - older version; the parent of `to` when omitted
 * @param to - newer version; the current model when omitted
 * @returns the difference and its request state
 * @throws Error not implemented in the skeleton: feature/13-player-app
 */
export function useModelDiff(from?: string, to?: string): UseModelDiffResult {
  return notImplemented(FEATURE.PLAYER_APP, from, to);
}
