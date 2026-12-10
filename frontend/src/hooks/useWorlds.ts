import { FEATURE } from '@/constants/features';
import type { WorldSummaryDto } from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/** Result of `useWorlds`. */
export interface UseWorldsResult {
  worlds: WorldSummaryDto[];
  loading: boolean;
}

/**
 * Worlds a session can be created for.
 *
 * @returns the worlds and their loading state
 * @throws Error not implemented in the skeleton: feature/14-admin-app
 */
export function useWorlds(): UseWorldsResult {
  return notImplemented(FEATURE.ADMIN_APP);
}
