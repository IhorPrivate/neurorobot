import { FEATURE } from '@/constants/features';
import type { AdminContextValue } from '@/context/AdminContext';
import { notImplemented } from '@/utils/notImplemented';

/**
 * The provider logic of `AdminContext`: fetch, realtime subscription, reducer.
 *
 * @param sessionId - id of the session
 * @returns the value `AdminProvider` publishes
 * @throws Error not implemented in the skeleton: feature/14-admin-app
 */
export function useDashboard(sessionId: string): AdminContextValue {
  return notImplemented(FEATURE.ADMIN_APP, sessionId);
}
