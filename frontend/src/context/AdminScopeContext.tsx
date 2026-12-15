import { createContext, useContext } from 'react';

import type { UseAdminSessionsResult } from '@/hooks/useAdminSessions';
import type { NeuroRobotEvent, ScreenTokenResponse } from '@/types';

/** What `AdminProvider` tells the pages beside the frozen `AdminContext` value (feature 14 plan, section 6). */
export type AdminSignal =
  /** An event judged `apply` by `useSnapshotSync`, after the reducer applied it. */
  | { kind: 'event'; event: NeuroRobotEvent }
  /** A step of this attempt was missed: refetch its replay. */
  | { kind: 'stepGap'; attemptId: string }
  /** A full dashboard load finished. */
  | { kind: 'loaded' };

/** Sessions, current session id, the once-shown screen link and the signal fan-out. */
export interface AdminScopeValue {
  sessions: UseAdminSessionsResult;
  /** `currentSessionId(sessions.sessions)`. */
  sessionId: string | null;
  /** Last create or rotate answer; memory only, this page load. */
  screenLink: ScreenTokenResponse | null;
  setScreenLink: (link: ScreenTokenResponse | null) => void;
  /** Registers a listener of signals; returns the function that removes it. Stable identity. */
  subscribe: (listener: (signal: AdminSignal) => void) => () => void;
}

/** The context itself, for providers and for tests that supply their own value. */
export const AdminScopeContext = createContext<AdminScopeValue | null>(null);

/**
 * The admin scope of the nearest `AdminProvider`.
 *
 * @throws Error outside an `AdminProvider`
 */
export function useAdminScope(): AdminScopeValue {
  const value = useContext(AdminScopeContext);
  if (value === null) throw new Error('useAdminScope must be used inside AdminProvider');
  return value;
}
