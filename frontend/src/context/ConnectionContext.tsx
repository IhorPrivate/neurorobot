import { createContext, type ReactElement, type ReactNode, useContext } from 'react';

import type { ConnectionStatus } from '@/services/realtimeClient';

/** Connection and synchronisation state of one route tree (docs/architecture.md f.2). */
export interface ConnectionContextValue {
  status: ConnectionStatus;
  /** True while a REST snapshot is being fetched after a connect or a gap. */
  syncing: boolean;
  /** ISO time of the last successful snapshot. */
  lastSyncAt: string | null;
  /** Fetches the snapshot again and resets the version counters. */
  resync: () => Promise<void>;
}

/** The context itself, for providers and for tests that supply their own value. */
export const ConnectionContext = createContext<ConnectionContextValue | null>(null);

/** Value before any connection exists. */
const INITIAL: ConnectionContextValue = {
  status: 'idle',
  syncing: false,
  lastSyncAt: null,
  resync: () => Promise.resolve(),
};

/** Props of `ConnectionProvider`. */
export interface ConnectionProviderProps {
  /** The live state; the idle state when omitted. */
  value?: ConnectionContextValue;
  children: ReactNode;
}

/**
 * Publishes the connection state to a route tree. Placeholder of the skeleton: it publishes the
 * given value or the idle state; the realtime logic that produces the value belongs to
 * feature/05-ui-kit.
 *
 * @param props - the value to publish and the subtree
 */
export function ConnectionProvider({ value = INITIAL, children }: ConnectionProviderProps): ReactElement {
  return <ConnectionContext value={value}>{children}</ConnectionContext>;
}

/**
 * The connection state of the nearest `ConnectionProvider`.
 *
 * @throws Error outside a `ConnectionProvider`
 */
export function useConnectionContext(): ConnectionContextValue {
  const value = useContext(ConnectionContext);
  if (value === null) throw new Error('useConnectionContext must be used inside ConnectionProvider');
  return value;
}
