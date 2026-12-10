import { FEATURE } from '@/constants/features';
import type { NeuroRobotEvent } from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/** Version counters of a fetched REST state (events.md section 5). */
export interface SnapshotVersions {
  /** `SessionSnapshot.version` of the fetched state. */
  sessionVersion: number;
  /** `PlayerSnapshot.version`; null for the admin and the screen role. */
  stateVersion: number | null;
  /** `LeaderboardView.version`; null when the fetched state holds no leaderboard. */
  leaderboardVersion: number | null;
}

/** What a role gives the synchronisation: how to fetch its state and how to apply an event. */
export interface SnapshotSyncOptions {
  /** Fetches the REST state of the role, stores it as the local state and returns its counters. */
  fetchSnapshot: () => Promise<SnapshotVersions>;
  /** Applies one event that was buffered during a fetch and passed the rules, in arrival order. */
  applyEvent: (event: NeuroRobotEvent) => void;
}

/** Verdict of the gap rule for one event. */
export type SyncDecision = 'apply' | 'ignore' | 'gap';

/** Result of `useSnapshotSync`. */
export interface UseSnapshotSyncResult {
  /** True while a REST snapshot is being fetched after a connect or a gap. */
  syncing: boolean;
  /** Fetches the snapshot again and resets the version counters. */
  resync: () => Promise<void>;
  /** Judges one live event; `gap` has already started the refetch, events meanwhile are buffered. */
  accept: (event: NeuroRobotEvent) => SyncDecision;
}

/**
 * The gap rule of events.md section 5, implemented once: version counters, refetch on a gap,
 * buffering of events while a fetch runs.
 *
 * @param options - the fetch and apply functions of the role
 * @returns `syncing`, `resync` and `accept`
 * @throws Error not implemented in the skeleton: feature/05-ui-kit
 */
export function useSnapshotSync(options: SnapshotSyncOptions): UseSnapshotSyncResult {
  return notImplemented(FEATURE.UI_KIT, options);
}
