import { useCallback, useEffect, useMemo, useReducer, useRef } from 'react';

import { ANALYTICS_REFRESH_MS } from '@/constants/admin';
import type { AdminContextValue } from '@/context/AdminContext';
import type { AdminScopeValue, AdminSignal } from '@/context/AdminScopeContext';
import { noteSessionArrival } from '@/hooks/useLessonTimer';
import type { SnapshotSyncOptions, SnapshotVersions } from '@/hooks/useSnapshotSync';
import { toApiProblem } from '@/services/authService';
import type { ApiProblem } from '@/services/httpClient';
import { getAdminDashboard } from '@/services/sessionService';
import type { AdminDashboard, AdminMeResponse, NeuroRobotEvent } from '@/types';
import { type AdminReducerAction, type AdminState, eventToAction, initialAdminState, reduceAdmin } from '@/utils/adminDashboard';
import { isUnauthorised } from '@/utils/adminProblems';

/** Result of `useDashboard`: the context value plus what the provider hands to the connection and the scope. */
export interface UseDashboardResult extends AdminContextValue {
  /** How the connection fetches the dashboard and applies events. */
  sync: SnapshotSyncOptions;
  /** Registers a listener of `AdminSignal`s; returns the function that removes it. Stable identity. */
  subscribe: AdminScopeValue['subscribe'];
}

type Listener = (signal: AdminSignal) => void;

/** Events after which the totals change; the analytics are loaded again shortly after them. */
function changesAnalytics(event: NeuroRobotEvent): boolean {
  if (event.type === 'training.progress') return event.data.status === 'QUEUED';
  return event.type === 'attempt.finished' || event.type === 'training.finished' || event.type === 'participant.status';
}

/** The dashboard of a session, accepted only when it is the session asked for. */
function ownDashboard(dashboard: AdminDashboard | null, sessionId: string | null): AdminDashboard | null {
  return dashboard !== null && dashboard.session.id === sessionId ? dashboard : null;
}

/**
 * The provider logic of `AdminContext`: fetch, realtime sync options, reducer. The dashboard of
 * another session than `sessionId` is never returned. Events are filtered before they touch the
 * state: a step of the attempt a row already shows changes nothing and renders nothing.
 *
 * @param sessionId - id of the session, or null when there is none
 * @param admin - the logged-in teacher the state starts with
 * @returns the value `AdminProvider` publishes, the sync options of the connection and `subscribe`
 */
export function useDashboard(sessionId: string | null, admin: AdminMeResponse | null = null): UseDashboardResult {
  const [state, reduce] = useReducer(
    (current: AdminState<ApiProblem>, action: AdminReducerAction<ApiProblem>) => reduceAdmin(current, action),
    admin,
    initialAdminState<ApiProblem>,
  );
  /** Every action goes through here, so the arrival of each session object is recorded for the lesson clock. */
  const dispatch = useCallback((action: AdminReducerAction<ApiProblem>): void => {
    if (action.type === 'dashboard/loaded') noteSessionArrival(action.dashboard.session);
    if (action.type === 'session/changed') noteSessionArrival(action.session);
    reduce(action);
  }, []);
  const listeners = useRef(new Set<Listener>());
  const analyticsTimer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const activeId = useRef(sessionId);

  useEffect(() => {
    activeId.current = sessionId;
    return () => {
      if (analyticsTimer.current !== null) clearTimeout(analyticsTimer.current);
      analyticsTimer.current = null;
    };
  }, [sessionId]);

  const subscribe = useCallback((listener: Listener): (() => void) => {
    listeners.current.add(listener);
    return () => {
      listeners.current.delete(listener);
    };
  }, []);

  const emit = useCallback((signal: AdminSignal): void => {
    listeners.current.forEach((listener) => {
      listener(signal);
    });
  }, []);

  /** One full load: the dashboard replaces the old one; a failure keeps the old one and is stored. */
  const load = useCallback(async (): Promise<SnapshotVersions> => {
    if (sessionId === null) throw new Error('No session to load');
    dispatch({ type: 'load/started' });
    try {
      const dashboard = await getAdminDashboard(sessionId);
      if (activeId.current === sessionId) {
        dispatch({ type: 'dashboard/loaded', dashboard });
        emit({ kind: 'loaded' });
      }
      return {
        sessionVersion: dashboard.session.version,
        stateVersion: null,
        leaderboardVersion: dashboard.leaderboard.version,
      };
    } catch (failure) {
      if (activeId.current === sessionId) {
        dispatch({ type: 'load/failed', error: toApiProblem(failure) });
        if (isUnauthorised(failure)) dispatch({ type: 'me/loaded', admin: null });
      }
      throw failure;
    }
  }, [sessionId, emit, dispatch]);

  const refresh = useCallback(async (): Promise<void> => {
    if (sessionId === null) return;
    try {
      await load();
    } catch {
      // Stored as `error` by `load`; the old dashboard stays.
    }
  }, [sessionId, load]);

  /** Loads only the analytics, at most once per `ANALYTICS_REFRESH_MS`, after an event changed the totals. */
  const scheduleAnalytics = useCallback((): void => {
    if (sessionId === null || analyticsTimer.current !== null) return;
    analyticsTimer.current = setTimeout(() => {
      analyticsTimer.current = null;
      getAdminDashboard(sessionId).then(
        (dashboard) => {
          if (activeId.current === sessionId) dispatch({ type: 'analytics/loaded', analytics: dashboard.analytics });
        },
        (failure: unknown) => {
          if (isUnauthorised(failure)) dispatch({ type: 'me/loaded', admin: null });
        },
      );
    }, ANALYTICS_REFRESH_MS);
  }, [sessionId, dispatch]);

  const sync = useMemo<SnapshotSyncOptions>(
    () => ({
      fetchSnapshot: load,
      applyEvent: (event) => {
        const action = eventToAction(event);
        if (action !== null) dispatch(action);
        emit({ kind: 'event', event });
        if (changesAnalytics(event)) scheduleAnalytics();
      },
      refetchOnSessionEvent: true,
      onStepGap: (attemptId) => {
        emit({ kind: 'stepGap', attemptId });
      },
    }),
    [load, emit, scheduleAnalytics, dispatch],
  );

  const dashboard = ownDashboard(state.dashboard, sessionId);
  return useMemo(
    () => ({
      admin: state.admin,
      dashboard,
      loading: state.loading,
      error: state.error,
      dispatch,
      refresh,
      sync,
      subscribe,
    }),
    [state.admin, dashboard, state.loading, state.error, dispatch, refresh, sync, subscribe],
  );
}
