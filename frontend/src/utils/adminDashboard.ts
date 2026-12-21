import type {
  AdminDashboard,
  AdminMeResponse,
  AdminSessionSummaryDto,
  DashboardAnalyticsDto,
  DashboardParticipantDto,
  LeaderboardView,
  NeuroRobotEvent,
  ParticipantStatusData,
  SessionSnapshot,
} from '@/types';

/** The part of `AdminContextValue` the reducer owns; `E` is the error type (`ApiProblem` in the hook). */
export interface AdminState<E> {
  admin: AdminMeResponse | null;
  dashboard: AdminDashboard | null;
  /** True while the dashboard is being loaded. */
  loading: boolean;
  error: E | null;
}

/** Actions of the admin reducer: the exported `AdminAction` members plus the internal ones. */
export type AdminReducerAction<E> =
  | { type: 'me/loaded'; admin: AdminMeResponse | null }
  | { type: 'dashboard/loaded'; dashboard: AdminDashboard }
  | { type: 'session/changed'; session: SessionSnapshot }
  | { type: 'participant/changed'; data: ParticipantStatusData }
  | { type: 'leaderboard/changed'; leaderboard: LeaderboardView }
  | { type: 'reset' }
  | { type: 'event/applied'; event: NeuroRobotEvent }
  | { type: 'analytics/loaded'; analytics: DashboardAnalyticsDto }
  | { type: 'load/started' }
  | { type: 'load/failed'; error: E };

/** State before anything is loaded. */
export function initialAdminState<E>(admin: AdminMeResponse | null): AdminState<E> {
  return { admin, dashboard: null, loading: false, error: null };
}

/** A row for a participant the dashboard has not listed yet (plan section 6). */
function newRow(data: ParticipantStatusData): DashboardParticipantDto {
  return {
    participant: data.participant,
    stage: data.stage,
    stages: data.stages,
    walletBalance: 0,
    currentModelId: '',
    currentModelRevision: 1,
    hiddenLayerSizes: [],
    activeAttemptId: null,
    activeTrainingJobId: null,
    lastStrategy: null,
    stageScores: [],
    overallScore: 0,
  };
}

/** Replaces one row; the state is returned as it is when the row is unknown or `change` returns the same row. */
function withRow<E>(
  state: AdminState<E>,
  participantId: string,
  change: (row: DashboardParticipantDto) => DashboardParticipantDto,
): AdminState<E> {
  const { dashboard } = state;
  if (dashboard === null) return state;
  const index = dashboard.participants.findIndex((row) => row.participant.participantId === participantId);
  const row = dashboard.participants[index];
  if (row === undefined) return state;
  const next = change(row);
  if (next === row) return state;
  const participants = dashboard.participants.slice();
  participants[index] = next;
  return { ...state, dashboard: { ...dashboard, participants } };
}

/** Effect of a live event on one participant's row (plan section 6 table). */
function applyEvent<E>(state: AdminState<E>, event: NeuroRobotEvent): AdminState<E> {
  switch (event.type) {
    case 'attempt.step': {
      const { participantId, attemptId } = event.data;
      return withRow(state, participantId, (row) =>
        row.activeAttemptId === attemptId ? row : { ...row, activeAttemptId: attemptId },
      );
    }
    case 'attempt.finished': {
      const { participantId, stages, scores, walletBalance } = event.data;
      return withRow(state, participantId, (row) => ({
        ...row,
        stages,
        stageScores: scores.stages,
        overallScore: scores.overallScore,
        walletBalance,
        activeAttemptId: null,
      }));
    }
    case 'model.updated': {
      const { participantId, modelId, revision, hiddenLayerSizes } = event.data;
      return withRow(state, participantId, (row) => ({
        ...row,
        currentModelId: modelId,
        currentModelRevision: revision,
        hiddenLayerSizes,
      }));
    }
    case 'training.progress': {
      const { participantId, jobId } = event.data;
      return withRow(state, participantId, (row) =>
        row.activeTrainingJobId === jobId ? row : { ...row, activeTrainingJobId: jobId },
      );
    }
    case 'training.finished': {
      const { participantId, walletBalance, job } = event.data;
      return withRow(state, participantId, (row) => ({
        ...row,
        activeTrainingJobId: null,
        walletBalance,
        lastStrategy: job.strategy,
      }));
    }
    case 'session.updated':
    case 'session.paused':
    case 'session.resumed':
    case 'session.finished':
    case 'participant.status':
    case 'leaderboard.updated':
    case 'presentation.updated':
      return state;
  }
}

/**
 * Reducer of the teacher's state. Events before the first load are dropped; every change is an
 * idempotent replacement, and a stale session or leaderboard version is ignored.
 *
 * @param state - current state
 * @param action - what happened
 */
export function reduceAdmin<E>(state: AdminState<E>, action: AdminReducerAction<E>): AdminState<E> {
  const { dashboard } = state;
  switch (action.type) {
    case 'me/loaded':
      return { ...state, admin: action.admin };
    case 'load/started':
      return { ...state, loading: true };
    case 'load/failed':
      return { ...state, loading: false, error: action.error };
    case 'dashboard/loaded':
      return { ...state, dashboard: action.dashboard, loading: false, error: null };
    case 'reset':
      return { ...state, dashboard: null, loading: false, error: null };
    case 'session/changed':
      if (dashboard === null || action.session.version < dashboard.session.version) return state;
      return { ...state, dashboard: { ...dashboard, session: action.session } };
    case 'participant/changed': {
      if (dashboard === null) return state;
      const { data } = action;
      const id = data.participant.participantId;
      if (!dashboard.participants.some((row) => row.participant.participantId === id)) {
        return { ...state, dashboard: { ...dashboard, participants: [...dashboard.participants, newRow(data)] } };
      }
      return withRow(state, id, (row) => ({ ...row, participant: data.participant, stage: data.stage, stages: data.stages }));
    }
    case 'leaderboard/changed':
      if (dashboard === null || action.leaderboard.version <= dashboard.leaderboard.version) return state;
      return { ...state, dashboard: { ...dashboard, leaderboard: action.leaderboard } };
    case 'analytics/loaded':
      if (dashboard === null) return state;
      return { ...state, dashboard: { ...dashboard, analytics: action.analytics } };
    case 'event/applied':
      return applyEvent(state, action.event);
  }
}

/**
 * The action an event causes, or null when the dashboard ignores it.
 *
 * @param event - an event judged `apply` by the gap rule
 */
export function eventToAction(event: NeuroRobotEvent): AdminReducerAction<never> | null {
  switch (event.type) {
    case 'session.updated':
    case 'session.paused':
    case 'session.resumed':
    case 'session.finished':
      return { type: 'session/changed', session: event.data.session };
    case 'participant.status':
      return { type: 'participant/changed', data: event.data };
    case 'leaderboard.updated':
      return { type: 'leaderboard/changed', leaderboard: event.data };
    case 'attempt.step':
    case 'attempt.finished':
    case 'model.updated':
    case 'training.progress':
    case 'training.finished':
      return { type: 'event/applied', event };
    case 'presentation.updated':
      return null;
  }
}

/**
 * The session the home page shows: the first one in the lobby or active, else the newest if it is
 * finished, else none.
 *
 * @param items - the teacher's sessions, newest first
 * @returns its id, or null
 */
export function currentSessionId(items: readonly AdminSessionSummaryDto[]): string | null {
  const live = items.find((item) => item.session.status === 'LOBBY' || item.session.status === 'ACTIVE');
  if (live !== undefined) return live.session.id;
  const first = items[0];
  return first?.session.status === 'FINISHED' ? first.session.id : null;
}

/**
 * The list with the dashboard's (newer) snapshot of its session laid over the listed one, so a
 * command or an event changes the list without a reload.
 *
 * @param items - the listed sessions
 * @param session - the session of the dashboard, if any
 */
export function withLiveSession(
  items: AdminSessionSummaryDto[],
  session: SessionSnapshot | null,
): AdminSessionSummaryDto[] {
  if (session === null) return items;
  const index = items.findIndex((item) => item.session.id === session.id);
  const item = items[index];
  if (item === undefined || session.version < item.session.version) return items;
  const next = items.slice();
  next[index] = { ...item, session };
  return next;
}
