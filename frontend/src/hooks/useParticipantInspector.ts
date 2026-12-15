import { useCallback, useEffect, useReducer, useRef } from 'react';

import { useAdminContext } from '@/context/AdminContext';
import { useAdminScope } from '@/context/AdminScopeContext';
import { ApiProblem, isApiProblem } from '@/services/httpClient';
import {
  inspectAttemptReplay,
  inspectAttempts,
  inspectModel,
  inspectModelVersions,
} from '@/services/inspectorService';
import type {
  AttemptDto,
  AttemptReplay,
  AttemptStepDto,
  ModelDto,
  ModelVersionSummaryDto,
} from '@/types';

/** Result of `useParticipantInspector`. */
export interface UseParticipantInspectorResult {
  model: ModelDto | null;
  versions: ModelVersionSummaryDto[];
  attempts: AttemptDto[];
  /** The replay opened with `openReplay`, or null. */
  replay: AttemptReplay | null;
  openReplay: (attemptId: string) => void;
  /** Steps of the participant's running attempt, from the admin topic. */
  liveSteps: AttemptStepDto[];
  loading: boolean;
  error: ApiProblem | null;
}

/** State of the inspector; `scope` names the participant it belongs to. */
export interface InspectorState {
  scope: string;
  model: ModelDto | null;
  versions: ModelVersionSummaryDto[];
  attempts: AttemptDto[];
  replay: AttemptReplay | null;
  liveAttemptId: string | null;
  liveSteps: AttemptStepDto[];
  loading: boolean;
  error: ApiProblem | null;
}

/** Changes of the inspector state; every action names the scope it was requested for. */
export type InspectorAction =
  | { scope: string; type: 'model'; model: ModelDto; versions: ModelVersionSummaryDto[] }
  | { scope: string; type: 'attempts'; attempts: AttemptDto[] }
  | { scope: string; type: 'replay'; replay: AttemptReplay }
  | { scope: string; type: 'live'; attemptId: string; steps: AttemptStepDto[] }
  | { scope: string; type: 'step'; attemptId: string; step: AttemptStepDto }
  | { scope: string; type: 'liveEnded' }
  | { scope: string; type: 'loaded' }
  | { scope: string; type: 'failed'; error: ApiProblem };

/**
 * Empty inspector state of a scope.
 *
 * @param scope - participant key
 * @param loading - a first load is expected
 */
export function initialInspector(scope: string, loading: boolean): InspectorState {
  return {
    scope,
    model: null,
    versions: [],
    attempts: [],
    replay: null,
    liveAttemptId: null,
    liveSteps: [],
    loading,
    error: null,
  };
}

/** Steps of one attempt by step number: later entries replace earlier ones. */
function mergeSteps(existing: readonly AttemptStepDto[], incoming: readonly AttemptStepDto[]): AttemptStepDto[] {
  const byNo = new Map<number, AttemptStepDto>();
  for (const step of [...existing, ...incoming]) byNo.set(step.stepNo, step);
  return [...byNo.values()].toSorted((a, b) => a.stepNo - b.stepNo);
}

/**
 * Reducer of the inspector state; an action of another scope starts from the empty state.
 *
 * @param state - current state
 * @param action - the change
 */
export function inspectorReducer(state: InspectorState, action: InspectorAction): InspectorState {
  const base = state.scope === action.scope ? state : initialInspector(action.scope, true);
  switch (action.type) {
    case 'model':
      return { ...base, model: action.model, versions: action.versions };
    case 'attempts':
      return { ...base, attempts: action.attempts };
    case 'replay':
      return { ...base, replay: action.replay };
    case 'live': {
      const same = base.liveAttemptId === action.attemptId;
      return { ...base, liveAttemptId: action.attemptId, liveSteps: mergeSteps(same ? base.liveSteps : [], action.steps) };
    }
    case 'step': {
      const same = base.liveAttemptId === action.attemptId;
      return { ...base, liveAttemptId: action.attemptId, liveSteps: mergeSteps(same ? base.liveSteps : [], [action.step]) };
    }
    case 'liveEnded':
      return { ...base, liveAttemptId: null, liveSteps: [] };
    case 'loaded':
      return { ...base, loading: false };
    case 'failed':
      return { ...base, loading: false, error: action.error };
  }
}

/**
 * The error as an `ApiProblem`: a network failure becomes a status 0 problem.
 *
 * @param error - a caught value
 */
export function inspectorProblem(error: unknown): ApiProblem {
  if (isApiProblem(error)) return error;
  return new ApiProblem({ type: 'about:blank', title: 'Network error', status: 0, code: 'INTERNAL_ERROR' });
}

/**
 * Read-only view of one participant for the teacher: model, versions, attempts, replay.
 * With an empty `sessionId` it is idle.
 *
 * @param sessionId - id of the session
 * @param participantId - id of the participant
 * @returns the participant's data and the request state
 */
export function useParticipantInspector(sessionId: string, participantId: string): UseParticipantInspectorResult {
  const { subscribe } = useAdminScope();
  const { dispatch: dispatchAdmin } = useAdminContext();
  const scope = `${sessionId}/${participantId}`;
  const [stored, dispatch] = useReducer(inspectorReducer, undefined, () => initialInspector(scope, sessionId !== ''));
  const state = stored.scope === scope ? stored : initialInspector(scope, sessionId !== '');
  const generation = useRef(0);
  const replaySeq = useRef(0);
  const latest = useRef(state);
  useEffect(() => {
    latest.current = state;
  });

  useEffect(() => {
    generation.current += 1;
    const gen = generation.current;
    if (sessionId === '') return undefined;
    const alive = (): boolean => generation.current === gen;
    const seq = { model: 0, attempts: 0, live: 0 };
    const fail = (error: unknown): void => {
      if (!alive()) return;
      if (isApiProblem(error) && error.status === 401) dispatchAdmin({ type: 'me/loaded', admin: null });
      dispatch({ scope, type: 'failed', error: inspectorProblem(error) });
    };

    const loadLive = async (attemptId: string): Promise<void> => {
      const n = ++seq.live;
      try {
        const replay = await inspectAttemptReplay(sessionId, participantId, attemptId);
        if (alive() && n === seq.live) dispatch({ scope, type: 'live', attemptId, steps: replay.steps });
      } catch (error: unknown) {
        fail(error);
      }
    };
    const loadModel = async (): Promise<void> => {
      const n = ++seq.model;
      try {
        const [model, history] = await Promise.all([
          inspectModel(sessionId, participantId),
          inspectModelVersions(sessionId, participantId),
        ]);
        if (alive() && n === seq.model) dispatch({ scope, type: 'model', model, versions: history.items });
      } catch (error: unknown) {
        fail(error);
      }
    };
    const loadAttempts = async (): Promise<void> => {
      const n = ++seq.attempts;
      try {
        const list = await inspectAttempts(sessionId, participantId);
        if (!alive() || n !== seq.attempts) return;
        dispatch({ scope, type: 'attempts', attempts: list.items });
        const running = list.items.find((attempt) => attempt.status === 'RUNNING');
        if (running !== undefined && latest.current.liveAttemptId !== running.id) await loadLive(running.id);
      } catch (error: unknown) {
        fail(error);
      }
    };
    const loadAll = (): Promise<void> => Promise.all([loadModel(), loadAttempts()]).then(() => undefined);

    void loadAll().then(() => {
      if (alive()) dispatch({ scope, type: 'loaded' });
    });

    return subscribe((signal) => {
      if (signal.kind === 'loaded') {
        void loadAll();
      } else if (signal.kind === 'stepGap') {
        const { liveAttemptId, attempts } = latest.current;
        const ours =
          signal.attemptId === liveAttemptId ||
          attempts.some((attempt) => attempt.id === signal.attemptId && attempt.status === 'RUNNING');
        if (ours) void loadLive(signal.attemptId);
      } else if (signal.event.type === 'attempt.step') {
        const { data } = signal.event;
        if (data.participantId === participantId) dispatch({ scope, type: 'step', attemptId: data.attemptId, step: data.step });
      } else if (signal.event.type === 'attempt.finished') {
        if (signal.event.data.participantId === participantId) {
          dispatch({ scope, type: 'liveEnded' });
          void loadAttempts();
        }
      } else if (signal.event.type === 'model.updated') {
        if (signal.event.data.participantId === participantId) void loadModel();
      }
    });
  }, [sessionId, participantId, scope, subscribe, dispatchAdmin]);

  const openReplay = useCallback(
    (attemptId: string): void => {
      if (sessionId === '') return;
      const gen = generation.current;
      const n = ++replaySeq.current;
      inspectAttemptReplay(sessionId, participantId, attemptId).then(
        (replay) => {
          if (generation.current === gen && n === replaySeq.current) dispatch({ scope, type: 'replay', replay });
        },
        (error: unknown) => {
          if (generation.current !== gen) return;
          if (isApiProblem(error) && error.status === 401) dispatchAdmin({ type: 'me/loaded', admin: null });
          else if (!(isApiProblem(error) && error.status === 404)) dispatch({ scope, type: 'failed', error: inspectorProblem(error) });
        },
      );
    },
    [sessionId, participantId, scope, dispatchAdmin],
  );

  return {
    model: state.model,
    versions: state.versions,
    attempts: state.attempts,
    replay: state.replay,
    openReplay,
    liveSteps: state.liveSteps,
    loading: state.loading,
    error: state.error,
  };
}
