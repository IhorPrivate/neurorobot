import { createContext, type ReactElement, type ReactNode, useContext, useEffect, useMemo, useState } from 'react';

import { useRealtime } from '@/hooks/useRealtime';
import { type NotedVersions, type SnapshotSyncOptions, useSnapshotSync } from '@/hooks/useSnapshotSync';
import type { ConnectionStatus, RealtimeRole } from '@/services/realtimeClient';

/** Connection and synchronisation state of one route tree (docs/architecture.md f.2). */
export interface ConnectionContextValue {
  status: ConnectionStatus;
  /** True while a REST snapshot is being fetched after a connect or a gap. */
  syncing: boolean;
  /** ISO time of the last successful snapshot. */
  lastSyncAt: string | null;
  /** Fetches the snapshot again and resets the version counters. */
  resync: () => Promise<void>;
  /** Reports versions of a REST command response (`stateVersion`), see `useSnapshotSync`. */
  noteVersions: (versions: NotedVersions) => void;
}

/** The context itself, for providers and for tests that supply their own value. */
export const ConnectionContext = createContext<ConnectionContextValue | null>(null);

/** Value before any connection exists. */
const INITIAL: ConnectionContextValue = {
  status: 'idle',
  syncing: false,
  lastSyncAt: null,
  resync: () => Promise.resolve(),
  noteVersions: () => undefined,
};

/** Props of `ConnectionProvider`. */
export interface ConnectionProviderProps {
  /** A ready value to publish as it is (tests, fixed states); wins over `role`. */
  value?: ConnectionContextValue;
  /** Opens the socket of this role; without a role and a value the idle state is published. */
  role?: RealtimeRole;
  /** Destinations of events.md to subscribe to. */
  destinations?: readonly string[];
  /** How the role fetches its REST state and applies events; without it only the status is live. */
  sync?: SnapshotSyncOptions;
  /** Clock for `lastSyncAt`. */
  now?: () => Date;
  /** Receives the count of failed socket opens in a row (0 after a successful open). */
  onFailedOpens?: (failures: number) => void;
  children: ReactNode;
}

const NO_DESTINATIONS: readonly string[] = [];
const NO_SYNC: SnapshotSyncOptions = {
  fetchSnapshot: () => Promise.resolve({ sessionVersion: 0, stateVersion: null, leaderboardVersion: null }),
  applyEvent: () => undefined,
};

interface LiveProps {
  role: RealtimeRole;
  destinations: readonly string[];
  sync: SnapshotSyncOptions | undefined;
  now: () => Date;
  onFailedOpens: ((failures: number) => void) | undefined;
  children: ReactNode;
}

/** Socket, snapshot sync and the value of one live connection. */
function LiveConnection({ role, destinations, sync, now, onFailedOpens, children }: LiveProps): ReactElement {
  const [lastSyncAt, setLastSyncAt] = useState<string | null>(null);
  const hasSync = sync !== undefined;
  const base = sync ?? NO_SYNC;

  const { syncing, resync, accept, noteVersions } = useSnapshotSync({
    ...base,
    fetchSnapshot: async () => {
      const versions = await base.fetchSnapshot();
      setLastSyncAt(now().toISOString());
      return versions;
    },
  });

  const { status } = useRealtime(role, destinations, (event) => {
    if (hasSync && accept(event) === 'apply') base.applyEvent(event);
  }, onFailedOpens);

  useEffect(() => {
    if (status === 'online' && hasSync) void resync();
  }, [status, hasSync, resync]);

  const value = useMemo<ConnectionContextValue>(
    () => ({
      status,
      syncing,
      lastSyncAt,
      resync: hasSync ? resync : INITIAL.resync,
      noteVersions: hasSync ? noteVersions : INITIAL.noteVersions,
    }),
    [status, syncing, lastSyncAt, resync, noteVersions, hasSync],
  );
  return <ConnectionContext value={value}>{children}</ConnectionContext>;
}

/**
 * Publishes the connection state to a route tree: the given `value`, or the live state of the
 * socket of `role` (resynced each time it becomes online), or the idle state.
 *
 * @param props - the value or the role, destinations and sync options, and the subtree
 */
export function ConnectionProvider({
  value,
  role,
  destinations = NO_DESTINATIONS,
  sync,
  now = () => new Date(),
  onFailedOpens,
  children,
}: ConnectionProviderProps): ReactElement {
  if (value === undefined && role !== undefined) {
    return (
      <LiveConnection role={role} destinations={destinations} sync={sync} now={now} onFailedOpens={onFailedOpens}>
        {children}
      </LiveConnection>
    );
  }
  return <ConnectionContext value={value ?? INITIAL}>{children}</ConnectionContext>;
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
