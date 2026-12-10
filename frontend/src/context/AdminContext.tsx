import { createContext, type ReactElement, type ReactNode, useContext } from 'react';

import type { ApiProblem } from '@/services/httpClient';
import type {
  AdminDashboard,
  AdminMeResponse,
  LeaderboardView,
  ParticipantStatusData,
  SessionSnapshot,
} from '@/types';

/** Actions of the admin reducer (docs/architecture.md f.2). */
export type AdminAction =
  | { type: 'me/loaded'; admin: AdminMeResponse | null }
  | { type: 'dashboard/loaded'; dashboard: AdminDashboard }
  | { type: 'session/changed'; session: SessionSnapshot }
  | { type: 'participant/changed'; data: ParticipantStatusData }
  | { type: 'leaderboard/changed'; leaderboard: LeaderboardView }
  | { type: 'reset' };

/** Shared state of the `/admin` tree. */
export interface AdminContextValue {
  admin: AdminMeResponse | null;
  dashboard: AdminDashboard | null;
  loading: boolean;
  error: ApiProblem | null;
  dispatch: (action: AdminAction) => void;
  refresh: () => Promise<void>;
}

/** The context itself, for providers and for tests that supply their own value. */
export const AdminContext = createContext<AdminContextValue | null>(null);

/** Value before anything is loaded. */
const INITIAL: AdminContextValue = {
  admin: null,
  dashboard: null,
  loading: false,
  error: null,
  dispatch: () => undefined,
  refresh: () => Promise.resolve(),
};

/** Props of `AdminProvider`. */
export interface AdminProviderProps {
  children: ReactNode;
}

/**
 * Publishes the teacher's state to the `/admin` tree. Placeholder of the skeleton: it publishes
 * the empty state; feature/14-admin-app publishes the state of `useDashboard` instead.
 *
 * @param props - the subtree
 */
export function AdminProvider({ children }: AdminProviderProps): ReactElement {
  return <AdminContext value={INITIAL}>{children}</AdminContext>;
}

/**
 * The teacher's state of the nearest `AdminProvider`.
 *
 * @throws Error outside an `AdminProvider`
 */
export function useAdminContext(): AdminContextValue {
  const value = useContext(AdminContext);
  if (value === null) throw new Error('useAdminContext must be used inside AdminProvider');
  return value;
}
