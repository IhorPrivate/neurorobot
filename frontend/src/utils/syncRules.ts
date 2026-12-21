import { EVENT } from '@/constants/events';
import { NETWORK_TEXTS } from '@/constants/networkTexts';
import type { NeuroRobotEvent } from '@/types';
import type { ConnectionStatus, SyncCounters } from '@/types/network';

/** Verdict of the rules for one event. */
export type SyncVerdict = 'apply' | 'ignore' | 'gap';

/** How many event ids are remembered for the duplicate check. */
export const SEEN_IDS_LIMIT = 500;

/** The version counters of one connection (events.md section 5); never mutated, replaced by `judgeEvent`. */
export interface SyncState {
  /** Last applied session version. */
  sessionVersion: number;
  /** Participant state version of the fetched state, until the first event names its participant. */
  pendingStateVersion: number | null;
  /** Known participant state version per participant id. */
  stateVersions: Readonly<Record<string, number>>;
  leaderboardVersion: number | null;
  /** Last step number per attempt id. */
  steps: Readonly<Record<string, number>>;
  /** Last completed-episode count per job id. */
  episodes: Readonly<Record<string, number>>;
  /** Last event ids, oldest first. */
  seenIds: readonly string[];
}

/** Result of `judgeEvent`. */
export interface JudgeResult {
  verdict: SyncVerdict;
  /** The counters after the event; unchanged unless the verdict is `apply`. */
  state: SyncState;
  /** Set when the gap is a missing step of this attempt (refetch the replay), else null. */
  stepGapAttemptId: string | null;
}

/**
 * Counters of a freshly fetched state; every older counter is dropped.
 *
 * @param counters - versions of the fetched REST state
 */
export function initialSyncState(counters: SyncCounters): SyncState {
  return {
    sessionVersion: counters.sessionVersion,
    pendingStateVersion: counters.stateVersion,
    stateVersions: {},
    leaderboardVersion: counters.leaderboardVersion,
    steps: {},
    episodes: {},
    seenIds: [],
  };
}

type Judgement = { verdict: 'apply'; patch: Partial<SyncState> } | { verdict: 'ignore' | 'gap'; stepGap?: string };

/** A counter that grows by one: `known` or `known + 1` apply, lower is ignored, higher is a gap. */
function nextBy(version: number, known: number): 'apply' | 'ignore' | 'gap' {
  if (version < known) return 'ignore';
  return version <= known + 1 ? 'apply' : 'gap';
}

function judgeState(state: SyncState, participantId: string, version: number): Judgement {
  const known = state.stateVersions[participantId] ?? state.pendingStateVersion;
  const verdict = known === null ? 'apply' : nextBy(version, known);
  if (verdict !== 'apply') return { verdict };
  return {
    verdict,
    patch: {
      pendingStateVersion: state.stateVersions[participantId] === undefined ? null : state.pendingStateVersion,
      stateVersions: { ...state.stateVersions, [participantId]: version },
    },
  };
}

function judgeKind(state: SyncState, event: NeuroRobotEvent): Judgement {
  switch (event.type) {
    case EVENT.MODEL_UPDATED:
    case EVENT.TRAINING_FINISHED:
    case EVENT.ATTEMPT_FINISHED:
      return judgeState(state, event.data.participantId, event.data.stateVersion);
    case EVENT.ATTEMPT_STEP: {
      const { attemptId, step } = event.data;
      const last = state.steps[attemptId];
      if (last !== undefined && step.stepNo <= last) return { verdict: 'ignore' };
      if (last !== undefined && step.stepNo > last + 1) return { verdict: 'gap', stepGap: attemptId };
      return { verdict: 'apply', patch: { steps: { ...state.steps, [attemptId]: step.stepNo } } };
    }
    case EVENT.TRAINING_PROGRESS: {
      const { jobId, completedEpisodes } = event.data;
      const last = state.episodes[jobId];
      if (last !== undefined && completedEpisodes < last) return { verdict: 'ignore' };
      const episodes = { ...state.episodes, [jobId]: Math.max(last ?? 0, completedEpisodes) };
      return { verdict: 'apply', patch: { episodes } };
    }
    case EVENT.LEADERBOARD_UPDATED: {
      const known = state.leaderboardVersion;
      if (known !== null && event.data.version <= known) return { verdict: 'ignore' };
      return { verdict: 'apply', patch: { leaderboardVersion: event.data.version } };
    }
    case EVENT.SESSION_UPDATED:
    case EVENT.SESSION_PAUSED:
    case EVENT.SESSION_RESUMED:
    case EVENT.SESSION_FINISHED:
    case EVENT.PARTICIPANT_STATUS:
    case EVENT.PRESENTATION_UPDATED:
      return { verdict: 'apply', patch: {} };
  }
}

/**
 * Judges one event by the gap rule of events.md section 5 and returns the new counters.
 *
 * @param state - counters so far
 * @param event - the event as it arrived
 */
export function judgeEvent(state: SyncState, event: NeuroRobotEvent): JudgeResult {
  const same = (verdict: SyncVerdict, stepGapAttemptId: string | null = null): JudgeResult => ({
    verdict,
    state,
    stepGapAttemptId,
  });
  if (state.seenIds.includes(event.id)) return same('ignore');

  const isSession = event.type.startsWith('session.');
  const version = event.sessionVersion;
  if (isSession && version < state.sessionVersion) return same('ignore');
  if (version > state.sessionVersion + 1) return same('gap');

  const judgement = judgeKind(state, event);
  if (judgement.verdict !== 'apply') return same(judgement.verdict, judgement.stepGap ?? null);

  return {
    verdict: 'apply',
    stepGapAttemptId: null,
    state: {
      ...state,
      ...judgement.patch,
      sessionVersion: Math.max(state.sessionVersion, version),
      seenIds: [...state.seenIds, event.id].slice(-SEEN_IDS_LIMIT),
    },
  };
}

/** Versions a caller learned outside the socket (REST command responses, events.md 5). */
export interface NotedVersions {
  /** A session version, for example of an admin command response. */
  sessionVersion?: number;
  /** The own participant state version of a player command response. */
  stateVersion?: number;
}

/**
 * True when a noted version lies more than `margin` above the counter it belongs to: the session
 * version, every known participant counter or the pending one (nothing known: false). With margin 1
 * this is the gap rule of events.md 5 for a REST answer; with margin 0 it tells that the fetched
 * snapshot is older than the answer.
 *
 * @param state - counters so far
 * @param versions - the noted versions
 * @param margin - how far above the counter a version may lie
 */
export function notedBeyond(state: SyncState, versions: NotedVersions, margin: number): boolean {
  const { sessionVersion, stateVersion } = versions;
  if (sessionVersion !== undefined && sessionVersion > state.sessionVersion + margin) return true;
  if (stateVersion === undefined) return false;
  const known = Object.values(state.stateVersions);
  if (known.length > 0) return known.some((v) => stateVersion > v + margin);
  return state.pendingStateVersion !== null && stateVersion > state.pendingStateVersion + margin;
}

/**
 * Raises the counters to versions learned from a REST response; never lowers them. Callers raise only
 * by at most one (`notedBeyond(state, versions, 1)` false); a larger jump is a gap and needs a refetch.
 * A state version raises every known participant counter, or the pending one before the first state
 * event (the player role sees only its own participant).
 *
 * @param state - counters so far
 * @param versions - the learned versions
 */
export function noteVersions(state: SyncState, versions: NotedVersions): SyncState {
  const { sessionVersion, stateVersion } = versions;
  let next = state;
  if (sessionVersion !== undefined && sessionVersion > next.sessionVersion) next = { ...next, sessionVersion };
  if (stateVersion !== undefined) {
    const keys = Object.keys(next.stateVersions);
    if (keys.length === 0) {
      next = { ...next, pendingStateVersion: Math.max(next.pendingStateVersion ?? stateVersion, stateVersion) };
    } else {
      const raised: Record<string, number> = {};
      for (const key of keys) raised[key] = Math.max(next.stateVersions[key] ?? stateVersion, stateVersion);
      next = { ...next, stateVersions: raised };
    }
  }
  return next;
}

/**
 * Counters after a step gap handed to the replay refetch: the attempt continues from the step that
 * arrived, so the following steps apply again (the consumer refetches the replay up to it).
 *
 * @param state - counters so far
 * @param event - the `attempt.step` event judged `gap`
 */
export function skipToStep(state: SyncState, event: NeuroRobotEvent): SyncState {
  if (event.type !== EVENT.ATTEMPT_STEP) return state;
  return { ...state, steps: { ...state.steps, [event.data.attemptId]: event.data.step.stepNo } };
}

/** What `ConnectionBanner` shows for a connection state. */
export interface BannerState {
  /** Text of the banner. */
  text: string;
  /** Whether a retry button is offered. */
  retry: boolean;
}

/**
 * Banner of a connection state; null when nothing is to be shown (online and in sync, or no socket).
 *
 * @param status - state of the socket
 * @param syncing - a REST snapshot is being fetched
 */
export function bannerState(status: ConnectionStatus, syncing: boolean): BannerState | null {
  switch (status) {
    case 'idle':
      return null;
    case 'online':
      return syncing ? { text: NETWORK_TEXTS.SYNCING, retry: false } : null;
    case 'connecting':
      return { text: NETWORK_TEXTS.CONNECTING, retry: false };
    case 'reconnecting':
      return { text: NETWORK_TEXTS.RECONNECTING, retry: true };
    case 'offline':
      return { text: NETWORK_TEXTS.OFFLINE, retry: true };
  }
}
