import { createContext, type ReactElement, type ReactNode, useContext, useMemo, useState } from 'react';

import { AdminScopeContext, type AdminScopeValue } from '@/context/AdminScopeContext';
import { ConnectionProvider } from '@/context/ConnectionContext';
import { WorldProvider } from '@/context/WorldContext';
import { useAdminSessions, type UseAdminSessionsResult } from '@/hooks/useAdminSessions';
import { useDashboard } from '@/hooks/useDashboard';
import { adminTopic, sessionTopic } from '@/services/realtimeClient';
import type { ApiProblem } from '@/services/httpClient';
import type {
  AdminDashboard,
  AdminMeResponse,
  LeaderboardView,
  ParticipantStatusData,
  ScreenTokenResponse,
  SessionSnapshot,
} from '@/types';
import { currentSessionId, withLiveSession } from '@/utils/adminDashboard';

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

/** Props of `AdminProvider`. */
export interface AdminProviderProps {
  /** The logged-in teacher, known to the gate before the provider mounts. */
  admin: AdminMeResponse;
  children: ReactNode;
}

const NO_DESTINATIONS: readonly string[] = [];

/**
 * The one provider of the guarded `/admin` tree: the teacher's sessions, the dashboard reducer, the
 * admin socket (re-created per session) and the world of the session. Publishes `AdminContext`
 * and `AdminScopeContext`.
 *
 * @param props - the teacher and the subtree
 */
export function AdminProvider({ admin, children }: AdminProviderProps): ReactElement {
  const listed = useAdminSessions();
  const dash = useDashboard(currentSessionId(listed.sessions), admin);
  const [screenLink, setScreenLink] = useState<ScreenTokenResponse | null>(null);

  const liveSession = dash.dashboard?.session ?? null;
  const items = useMemo(() => withLiveSession(listed.sessions, liveSession), [listed.sessions, liveSession]);
  const sessionId = currentSessionId(items);
  const { create, loading: listLoading, pending: listPending, error: listError } = listed;
  const sessions = useMemo<UseAdminSessionsResult>(
    () => ({
      sessions: items,
      live: items.find((item) => item.session.status === 'LOBBY' || item.session.status === 'ACTIVE') ?? null,
      create,
      loading: listLoading,
      pending: listPending,
      error: listError,
    }),
    [items, create, listLoading, listPending, listError],
  );

  const { sync, subscribe, dashboard, loading, error, dispatch, refresh } = dash;
  const context = useMemo<AdminContextValue>(
    () => ({ admin: dash.admin, dashboard, loading, error, dispatch, refresh }),
    [dash.admin, dashboard, loading, error, dispatch, refresh],
  );
  const ownLink = screenLink !== null && screenLink.sessionId === sessionId ? screenLink : null;
  const scope = useMemo<AdminScopeValue>(
    () => ({ sessions, sessionId, screenLink: ownLink, setScreenLink, subscribe }),
    [sessions, sessionId, ownLink, subscribe],
  );
  const destinations = useMemo(
    () => (sessionId === null ? NO_DESTINATIONS : [sessionTopic(sessionId), adminTopic(sessionId)]),
    [sessionId],
  );

  return (
    <AdminContext value={context}>
      <AdminScopeContext value={scope}>
        <ConnectionProvider
          key={sessionId ?? 'none'}
          {...(sessionId === null ? {} : { role: 'admin' as const })}
          destinations={destinations}
          sync={sync}
        >
          <WorldProvider world={dashboard?.world ?? null}>{children}</WorldProvider>
        </ConnectionProvider>
      </AdminScopeContext>
    </AdminContext>
  );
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
