import { useCallback, useEffect, useRef, useState } from 'react';

import type { NeuroRobotEvent } from '@/types';
import { initialSyncState, judgeEvent, type SyncState, type SyncVerdict } from '@/utils/syncRules';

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
  /** Player: refetch after every applied `session.*` event (events.md 5, additional rules). */
  refetchOnSessionEvent?: boolean;
  /** Called with the attempt id when a step is missing; the default is a full `resync()`. */
  onStepGap?: (attemptId: string) => void;
}

/** Verdict of the gap rule for one event. */
export type SyncDecision = SyncVerdict;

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
 * buffering of events while a fetch runs. A failed fetch keeps the old state; the next `resync`
 * retries.
 *
 * @param options - the fetch and apply functions of the role
 * @returns `syncing`, `resync` and `accept`
 */
export function useSnapshotSync(options: SnapshotSyncOptions): UseSnapshotSyncResult {
  const [syncing, setSyncing] = useState(false);
  const latest = useRef(options);
  const state = useRef<SyncState | null>(null);
  const buffer = useRef<NeuroRobotEvent[]>([]);
  const running = useRef<Promise<void> | null>(null);

  useEffect(() => {
    latest.current = options;
  });

  /** Judges the buffered events against the current counters; true when one of them was a gap. */
  const drain = useCallback((): boolean => {
    const queued = buffer.current;
    buffer.current = [];
    const current = state.current;
    if (current === null) return false;
    let next = current;
    for (const event of queued) {
      const result = judgeEvent(next, event);
      if (result.verdict === 'gap') {
        state.current = next;
        return true;
      }
      next = result.state;
      if (result.verdict === 'apply') latest.current.applyEvent(event);
    }
    state.current = next;
    return false;
  }, []);

  const run = useCallback(async (): Promise<void> => {
    setSyncing(true);
    let followUps = 1;
    let again = true;
    while (again) {
      again = false;
      try {
        state.current = initialSyncState(await latest.current.fetchSnapshot());
        // A gap found while the buffer is judged sets one follow-up load.
        again = drain() && followUps-- > 0;
      } catch {
        drain();
      }
    }
    running.current = null;
    setSyncing(false);
  }, [drain]);

  const resync = useCallback((): Promise<void> => {
    running.current ??= run();
    return running.current;
  }, [run]);

  const accept = useCallback(
    (event: NeuroRobotEvent): SyncDecision => {
      const current = state.current;
      if (running.current !== null || current === null) {
        buffer.current.push(event);
        if (running.current === null) void resync();
        return 'ignore';
      }
      const result = judgeEvent(current, event);
      state.current = result.state;
      if (result.verdict === 'gap') {
        const { onStepGap } = latest.current;
        if (result.stepGapAttemptId !== null && onStepGap) onStepGap(result.stepGapAttemptId);
        else void resync();
      } else if (result.verdict === 'apply' && latest.current.refetchOnSessionEvent === true) {
        if (event.type.startsWith('session.')) void resync();
      }
      return result.verdict;
    },
    [resync],
  );

  return { syncing, resync, accept };
}
