import { useCallback, useEffect, useRef, useState } from 'react';

import type { NeuroRobotEvent } from '@/types';
import {
  initialSyncState,
  judgeEvent,
  type NotedVersions,
  notedBeyond,
  noteVersions,
  skipToStep,
  type SyncState,
  type SyncVerdict,
} from '@/utils/syncRules';

export type { NotedVersions } from '@/utils/syncRules';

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
  /**
   * Judges one live event. A `gap` event is kept and judged again after the refetch it starts
   * (applied then through `applyEvent`); a step gap with `onStepGap` is handed to it instead.
   */
  accept: (event: NeuroRobotEvent) => SyncDecision;
  /**
   * Reports versions learned from a REST command response (`stateVersion` of the player's own
   * commands), judged like an event: known + 1 raises the counter, lower is ignored, higher starts
   * `resync()`; during a load, one newer than the fetched snapshot requests one more load.
   */
  noteVersions: (versions: NotedVersions) => void;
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
  /** A `resync()` or an applied buffered session event asked for one more load while one runs. */
  const requested = useRef(false);
  /** Versions noted since the last load; applied over the next fetched counters too. */
  const noted = useRef<NotedVersions[]>([]);

  useEffect(() => {
    latest.current = options;
  });

  /**
   * Judges the buffered events against the current counters. On a gap that needs a load it keeps
   * that event and the rest in the buffer and returns true.
   */
  const drain = useCallback((): boolean => {
    const queued = buffer.current;
    buffer.current = [];
    const current = state.current;
    if (current === null) return false;
    let next = current;
    for (const [position, event] of queued.entries()) {
      const result = judgeEvent(next, event);
      const { onStepGap, refetchOnSessionEvent, applyEvent } = latest.current;
      if (result.verdict === 'gap') {
        if (result.stepGapAttemptId !== null && onStepGap) {
          next = skipToStep(next, event);
          onStepGap(result.stepGapAttemptId);
          continue;
        }
        state.current = next;
        buffer.current = queued.slice(position);
        return true;
      }
      next = result.state;
      if (result.verdict !== 'apply') continue;
      applyEvent(event);
      // A session event newer than the fetched state changed the player's own state too (events.md 5).
      if (refetchOnSessionEvent === true && event.type.startsWith('session.') && event.sessionVersion > current.sessionVersion) {
        requested.current = true;
      }
    }
    state.current = next;
    return false;
  }, []);

  const run = useCallback(async (): Promise<void> => {
    setSyncing(true);
    let followUps = 1;
    let again = true;
    while (again) {
      requested.current = false;
      try {
        const fetched = initialSyncState(await latest.current.fetchSnapshot());
        // A command answered during the load and newer than the snapshot: load once more, never lay it over.
        if (noted.current.some((versions) => notedBeyond(fetched, versions, 0))) requested.current = true;
        state.current = fetched;
        noted.current = [];
        // A gap found while the buffer is judged sets one follow-up load; its events wait for it.
        const gap = drain();
        again = (gap && followUps-- > 0) || requested.current;
        if (gap && !again) buffer.current = [];
      } catch {
        drain();
        buffer.current = [];
        again = requested.current;
      }
    }
    running.current = null;
    setSyncing(false);
  }, [drain]);

  const resync = useCallback((): Promise<void> => {
    if (running.current !== null) requested.current = true;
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
        if (result.stepGapAttemptId !== null && onStepGap) {
          state.current = skipToStep(result.state, event);
          onStepGap(result.stepGapAttemptId);
        } else {
          // Judged again against the fetched counters (an equal version applies then).
          buffer.current.push(event);
          void resync();
        }
      } else if (result.verdict === 'apply' && latest.current.refetchOnSessionEvent === true) {
        if (event.type.startsWith('session.')) void resync();
      }
      return result.verdict;
    },
    [resync],
  );

  const note = useCallback(
    (versions: NotedVersions): void => {
      if (running.current !== null) noted.current.push(versions);
      else if (state.current === null) return;
      // More than one above the known version is a gap (events.md 5): refetch instead of raising.
      else if (notedBeyond(state.current, versions, 1)) void resync();
      else state.current = noteVersions(state.current, versions);
    },
    [resync],
  );

  return { syncing, resync, accept, noteVersions: note };
}
