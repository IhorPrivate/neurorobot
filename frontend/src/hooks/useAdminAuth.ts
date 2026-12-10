import { FEATURE } from '@/constants/features';
import type { ApiProblem } from '@/services/httpClient';
import type { AdminMeResponse } from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/** Result of `useAdminAuth`. */
export interface UseAdminAuthResult {
  /** The logged-in teacher, or null. */
  admin: AdminMeResponse | null;
  login: (username: string, password: string) => Promise<void>;
  logout: () => Promise<void>;
  /** True until the first identity check has answered. */
  checking: boolean;
  error: ApiProblem | null;
}

/**
 * Teacher identity, login and logout.
 *
 * @returns the teacher, the commands and the request state
 * @throws Error not implemented in the skeleton: feature/14-admin-app
 */
export function useAdminAuth(): UseAdminAuthResult {
  return notImplemented(FEATURE.ADMIN_APP);
}
