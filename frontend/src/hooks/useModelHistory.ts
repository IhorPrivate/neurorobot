import { FEATURE } from '@/constants/features';
import type { ModelVersionSummaryDto } from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/** Result of `useModelHistory`. */
export interface UseModelHistoryResult {
  versions: ModelVersionSummaryDto[];
  rollback: (modelId: string) => Promise<void>;
  loading: boolean;
  pending: boolean;
}

/**
 * Version history of the own model and rollback.
 *
 * @returns the versions, `rollback` and the request states
 * @throws Error not implemented in the skeleton: feature/13-player-app
 */
export function useModelHistory(): UseModelHistoryResult {
  return notImplemented(FEATURE.PLAYER_APP);
}
