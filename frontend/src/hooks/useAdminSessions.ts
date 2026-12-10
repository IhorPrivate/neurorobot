import { FEATURE } from '@/constants/features';
import type { ApiProblem } from '@/services/httpClient';
import type { AdminSessionSummaryDto, CreateSessionResponse } from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/** Result of `useAdminSessions`. */
export interface UseAdminSessionsResult {
  sessions: AdminSessionSummaryDto[];
  /** The session that is in the lobby or active, if any. */
  live: AdminSessionSummaryDto | null;
  create: (worldKey: string, worldVersion: string) => Promise<CreateSessionResponse>;
  loading: boolean;
  pending: boolean;
  error: ApiProblem | null;
}

/**
 * The teacher's sessions and creation of a new one.
 *
 * @returns the sessions, the live one, `create` and the request states
 * @throws Error not implemented in the skeleton: feature/14-admin-app
 */
export function useAdminSessions(): UseAdminSessionsResult {
  return notImplemented(FEATURE.ADMIN_APP);
}
