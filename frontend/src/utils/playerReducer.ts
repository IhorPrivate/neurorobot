import { EVENT } from '@/constants/events';
import type {
  AttemptDto,
  AttemptFinishedData,
  AttemptStepData,
  AttemptStepDto,
  EnvironmentStateDto,
  NeuroRobotEvent,
  PlayerSnapshot,
  SessionSnapshot,
  TrainingFinishedData,
  TrainingJobDto,
  TrainingJobStatus,
  TrainingProgressData,
  TrainingSummaryDto,
} from '@/types';

/*
 * The state types live here (and are re-exported by `context/PlayerContext`), because utils may not
 * import the context layer.
 */

/** The scored run in progress, built from `attempt.step` events (docs/architecture.md f.2). */
export interface LiveAttempt {
  attemptId: string;
  stageNo: number;
  attemptNo: number;
  tickIntervalMs: number;
  /** Steps confirmed by the server so far, in order. */
  steps: AttemptStepDto[];
  /** Last confirmed environment state. */
  state: EnvironmentStateDto;
  /** Set when attempt.finished arrived. */
  result: AttemptDto | null;
}

/** The unfinished training job, built from `training.progress` events. */
export interface LiveTraining {
  jobId: string;
  status: TrainingJobStatus;
  requestedEpisodes: number;
  completedEpisodes: number;
  /** One point per progress window, for the reward chart. */
  curve: Array<{ toEpisode: number; meanReward: number; successRate: number }>;
  summary: TrainingSummaryDto;
}

/** Actions of the player reducer. */
export type PlayerAction =
  | { type: 'snapshot/loaded'; snapshot: PlayerSnapshot }
  | { type: 'session/changed'; session: SessionSnapshot }
  | { type: 'state/patched'; stateVersion: number; patch: Partial<PlayerSnapshot> }
  | { type: 'attempt/step'; data: AttemptStepData }
  | { type: 'attempt/finished'; data: AttemptFinishedData }
  | { type: 'training/progress'; data: TrainingProgressData }
  | { type: 'training/finished'; data: TrainingFinishedData }
  | { type: 'reset' };

/** What the reducer holds. */
export interface PlayerState {
  snapshot: PlayerSnapshot | null;
  liveAttempt: LiveAttempt | null;
  liveTraining: LiveTraining | null;
}

/** State before anything is loaded. */
export const INITIAL_PLAYER_STATE: PlayerState = { snapshot: null, liveAttempt: null, liveTraining: null };

/** Tick length when the world has no level for the stage (should not happen). */
const FALLBACK_TICK_MS = 500;

const FINISHED_JOB: readonly TrainingJobStatus[] = ['COMPLETED', 'FAILED', 'CANCELLED'];

function tickFor(snapshot: PlayerSnapshot, stageNo: number): number {
  return snapshot.world.levels.find((level) => level.stageNo === stageNo)?.tickIntervalMs ?? FALLBACK_TICK_MS;
}

/** The live attempt after the snapshot's `activeAttempt` changed. */
function attemptFrom(prev: LiveAttempt | null, snapshot: PlayerSnapshot): LiveAttempt | null {
  const active = snapshot.activeAttempt;
  if (active === null) return prev?.result == null ? null : prev;
  if (prev?.attemptId === active.id) return prev;
  return {
    attemptId: active.id,
    stageNo: active.stageNo,
    attemptNo: active.attemptNo,
    tickIntervalMs: tickFor(snapshot, active.stageNo),
    steps: [],
    state: active.state,
    result: null,
  };
}

/** The live training after the snapshot's `activeTraining` changed. */
function trainingFrom(prev: LiveTraining | null, snapshot: PlayerSnapshot): LiveTraining | null {
  const active = snapshot.activeTraining;
  if (active === null) return prev !== null && FINISHED_JOB.includes(prev.status) ? prev : null;
  return {
    jobId: active.id,
    status: active.status,
    requestedEpisodes: active.requestedEpisodes,
    completedEpisodes: active.completedEpisodes,
    curve: prev?.jobId === active.id ? prev.curve : [],
    summary: active.summary,
  };
}

function withSnapshot(state: PlayerState, snapshot: PlayerSnapshot, rebuild: { attempt: boolean; training: boolean }): PlayerState {
  return {
    snapshot,
    liveAttempt: rebuild.attempt ? attemptFrom(state.liveAttempt, snapshot) : state.liveAttempt,
    liveTraining: rebuild.training ? trainingFrom(state.liveTraining, snapshot) : state.liveTraining,
  };
}

function onStep(state: PlayerState, data: AttemptStepData): PlayerState {
  const { snapshot } = state;
  if (snapshot === null) return state;
  const prev = state.liveAttempt?.attemptId === data.attemptId ? state.liveAttempt : null;
  const base: LiveAttempt = prev ?? {
    attemptId: data.attemptId,
    stageNo: data.stageNo,
    attemptNo: data.attemptNo,
    tickIntervalMs: tickFor(snapshot, data.stageNo),
    steps: [],
    state: data.step.state,
    result: null,
  };
  const last = base.steps.at(-1)?.stepNo ?? 0;
  if (data.step.stepNo !== last + 1) return prev === null ? { ...state, liveAttempt: base } : state;
  return { ...state, liveAttempt: { ...base, steps: [...base.steps, data.step], state: data.step.state } };
}

function onFinished(state: PlayerState, data: AttemptFinishedData): PlayerState {
  const { snapshot } = state;
  if (snapshot === null) return state;
  const used = data.stages.find((stage) => stage.stageNo === snapshot.stage)?.attemptsUsed ?? snapshot.attemptsUsed;
  const live = state.liveAttempt?.attemptId === data.attempt.id ? { ...state.liveAttempt, result: data.attempt } : null;
  // A snapshot of this version or newer was read after the event's commit and is authoritative: the payload of an
  // abort by the finish is read before the final freeze of the same transaction (no finalStanding).
  if (data.stateVersion <= snapshot.version) return { ...state, liveAttempt: live };
  return {
    ...state,
    snapshot: {
      ...snapshot,
      walletBalance: data.walletBalance,
      stages: data.stages,
      scores: data.scores,
      attemptsUsed: used,
      activeAttempt: null,
      version: Math.max(snapshot.version, data.stateVersion),
    },
    liveAttempt: live,
  };
}

function onProgress(state: PlayerState, data: TrainingProgressData): PlayerState {
  const prev = state.liveTraining?.jobId === data.jobId ? state.liveTraining : null;
  if (prev !== null && data.completedEpisodes < prev.completedEpisodes) return state;
  // A progress event of a finished job arrives late (note of 11): it must not reopen the job (R1-03).
  if (prev !== null && FINISHED_JOB.includes(prev.status)) return state;
  if (state.snapshot?.lastTraining?.id === data.jobId) return state;
  const curve = prev?.curve ?? [];
  const { window } = data;
  const grown =
    window !== null && window.toEpisode > (curve.at(-1)?.toEpisode ?? 0)
      ? [...curve, { toEpisode: window.toEpisode, meanReward: window.meanReward, successRate: window.successRate }]
      : curve;
  return {
    ...state,
    liveTraining: {
      jobId: data.jobId,
      status: data.status,
      requestedEpisodes: data.requestedEpisodes,
      completedEpisodes: data.completedEpisodes,
      curve: grown,
      summary: data.summary,
    },
  };
}

function onTrainingFinished(state: PlayerState, data: TrainingFinishedData): PlayerState {
  const { snapshot } = state;
  const job: TrainingJobDto = data.job;
  const live: LiveTraining = {
    jobId: job.id,
    status: job.status,
    requestedEpisodes: job.requestedEpisodes,
    completedEpisodes: job.completedEpisodes,
    curve: state.liveTraining?.jobId === job.id ? state.liveTraining.curve : [],
    summary: job.summary,
  };
  if (snapshot === null) return { ...state, liveTraining: live };
  return {
    snapshot: {
      ...snapshot,
      lastTraining: job,
      activeTraining: null,
      walletBalance: data.walletBalance,
      version: Math.max(snapshot.version, data.stateVersion),
    },
    liveAttempt: state.liveAttempt,
    liveTraining: live,
  };
}

/**
 * Pure reducer of the player state (plan 3.1).
 *
 * @param state - current state
 * @param action - what happened
 */
export function playerReducer(state: PlayerState, action: PlayerAction): PlayerState {
  switch (action.type) {
    case 'snapshot/loaded':
      return withSnapshot(state, action.snapshot, { attempt: true, training: true });
    case 'session/changed':
      return state.snapshot === null ? state : { ...state, snapshot: { ...state.snapshot, session: action.session } };
    case 'state/patched': {
      const { snapshot } = state;
      if (snapshot === null || action.stateVersion < snapshot.version) return state;
      return withSnapshot(state, { ...snapshot, ...action.patch, version: action.stateVersion }, {
        attempt: 'activeAttempt' in action.patch,
        training: 'activeTraining' in action.patch,
      });
    }
    case 'attempt/step':
      return onStep(state, action.data);
    case 'attempt/finished':
      return onFinished(state, action.data);
    case 'training/progress':
      return onProgress(state, action.data);
    case 'training/finished':
      return onTrainingFinished(state, action.data);
    case 'reset':
      return INITIAL_PLAYER_STATE;
  }
}

/**
 * The reducer action of an event, or null when the event is handled elsewhere or never reaches a
 * player: `model.updated` needs a REST read first (see `usePlayerSync`), `participant.status` and
 * `leaderboard.updated` are not for this role.
 *
 * @param event - an event that passed the gap rule
 */
export function eventToAction(event: NeuroRobotEvent): PlayerAction | null {
  switch (event.type) {
    case EVENT.SESSION_UPDATED:
    case EVENT.SESSION_PAUSED:
    case EVENT.SESSION_RESUMED:
    case EVENT.SESSION_FINISHED:
      return { type: 'session/changed', session: event.data.session };
    case EVENT.TRAINING_PROGRESS:
      return { type: 'training/progress', data: event.data };
    case EVENT.TRAINING_FINISHED:
      return { type: 'training/finished', data: event.data };
    case EVENT.ATTEMPT_STEP:
      return { type: 'attempt/step', data: event.data };
    case EVENT.ATTEMPT_FINISHED:
      return { type: 'attempt/finished', data: event.data };
    case EVENT.MODEL_UPDATED:
    case EVENT.PARTICIPANT_STATUS:
    case EVENT.LEADERBOARD_UPDATED:
    case EVENT.PRESENTATION_UPDATED:
      return null;
  }
}
