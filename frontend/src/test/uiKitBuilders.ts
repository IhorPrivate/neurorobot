import { fireEvent } from '@testing-library/react';

import type {
  AttemptStepDto,
  AvatarDto,
  DecisionTraceResponse,
  EnvironmentStateDto,
  EventOf,
  GridScene,
  GridState,
  LeaderboardRowDto,
  LeaderboardView,
  ModelArchitecture,
  ModelDiffResponse,
  ModelParameters,
  NeuroRobotEventType,
  SessionSnapshot,
  WorldViewDto,
} from '@/types';

/** Builders of the ui-kit tests (docs: feature 05 test-plan.md). */

/** Weight of the edge `to <- from` of tensor `layer`. */
export type WeightFill = number | ((layer: number, to: number, from: number) => number);

/**
 * Architecture from the unit count of every layer: `anArchitecture([4, 3, 3])` is 4 inputs, 3 hidden, 3 actions.
 *
 * @param units - units of each layer, input first
 */
export function anArchitecture(units: readonly number[]): ModelArchitecture {
  const last = units.length - 1;
  return {
    schemaVersion: 1,
    observationKeys: Array.from({ length: units[0] ?? 0 }, (_v, i) => `obs${String(i)}`),
    actionKeys: Array.from({ length: units[last] ?? 0 }, (_v, i) => `act${String(i)}`),
    layers: units.map((count, i) => ({
      kind: i === 0 ? 'INPUT' : i === last ? 'OUTPUT' : 'DENSE',
      units: count,
      activation: i === 0 ? 'LINEAR' : 'TANH',
    })),
  };
}

/**
 * Parameters of an architecture; `fill` is a number or a function of (layer, to, from).
 *
 * @param architecture - layers
 * @param fill - weight values
 * @param bias - value of every bias
 */
export function someParameters(architecture: ModelArchitecture, fill: WeightFill = 0.1, bias = 0.5): ModelParameters {
  const layers = architecture.layers;
  const weights = layers.slice(1).map((target, k) => {
    const cols = layers[k]?.units ?? 0;
    const rows = target.units;
    const values: number[] = [];
    for (let to = 0; to < rows; to += 1) {
      for (let from = 0; from < cols; from += 1) values.push(typeof fill === 'number' ? fill : fill(k, to, from));
    }
    return { rows, cols, values };
  });
  return { schemaVersion: 1, weights, biases: layers.slice(1).map((l) => Array.from({ length: l.units }, () => bias)) };
}

/**
 * Decision trace of one forward pass: every input is `input`, every edge row is computed from the parameters.
 *
 * @param architecture - layers
 * @param parameters - weights and biases the trace comes from
 * @param input - value of each observation
 */
export function aTrace(
  architecture: ModelArchitecture,
  parameters: ModelParameters = someParameters(architecture),
  input = 1,
): DecisionTraceResponse {
  const layers = architecture.layers;
  const edges: DecisionTraceResponse['edges'] = [];
  parameters.weights.forEach((tensor, layer) => {
    for (let to = 0; to < tensor.rows; to += 1) {
      for (let from = 0; from < tensor.cols; from += 1) {
        const weight = tensor.values[to * tensor.cols + from] ?? 0;
        edges.push({ layer, from, to, weight, input, contribution: weight * input });
      }
    }
  });
  const traceLayers = layers.map((spec, index) => ({
    index,
    kind: spec.kind,
    activation: spec.activation,
    neurons: Array.from({ length: spec.units }, (_v, n) => {
      const key = index === 0 ? (architecture.observationKeys[n] ?? null) : index === layers.length - 1 ? (architecture.actionKeys[n] ?? null) : null;
      const bias = index === 0 ? 0 : (parameters.biases[index - 1]?.[n] ?? 0);
      const sum = index === 0 ? input : edges.filter((e) => e.layer === index - 1 && e.to === n).reduce((s, e) => s + e.contribution, 0) + bias;
      return { index: n, key, weightedSum: sum, bias, activation: index === 0 ? input : Math.tanh(sum) };
    }),
  }));
  return {
    modelId: 'model-1',
    revision: 1,
    source: null,
    observationKeys: architecture.observationKeys,
    observation: architecture.observationKeys.map(() => input),
    layers: traceLayers,
    edges,
    actionScores: architecture.actionKeys.map((actionKey, i) => ({ actionKey, value: 1 - i })),
    chosenAction: architecture.actionKeys[0] ?? '',
  };
}

/**
 * Weight diff between two revisions.
 *
 * @param overrides - fields to change
 */
export function aDiff(overrides: Partial<ModelDiffResponse> = {}): ModelDiffResponse {
  return {
    fromModelId: 'model-1',
    fromRevision: 1,
    toModelId: 'model-2',
    toRevision: 2,
    comparable: true,
    changedCount: 1,
    weights: [{ layer: 0, to: 0, from: 0, before: 0.7, after: 0.2, delta: -0.5 }],
    biases: [],
    ...overrides,
  };
}

/** The scene of the map tests: 5 x 5, start (0,4) facing N, goal (4,0), wall (2,2), hazard (3,3), bonuses b1 (1,1) and b2 (3,1). */
export function aScene(): GridScene {
  return {
    width: 5,
    height: 5,
    rows: ['....G', '.1.2.', '..#..', '...H.', 'S....'],
    start: { x: 0, y: 4, heading: 'N' },
    goal: { x: 4, y: 0 },
    walls: [{ x: 2, y: 2 }],
    hazards: [{ x: 3, y: 3 }],
    bonuses: [
      { id: 'b1', x: 1, y: 1 },
      { id: 'b2', x: 3, y: 1 },
    ],
  };
}

/**
 * Environment state of the grid world.
 *
 * @param grid - fields of `GridState` to change
 * @param tick - tick of the state
 */
export function aState(grid: Partial<GridState> = {}, tick = 0): EnvironmentStateDto {
  const data: GridState = {
    mode: 'SCORED',
    x: 0,
    y: 4,
    heading: 'N',
    collectedBonusIds: [],
    visited: [20],
    collisions: 0,
    dangerousDecisions: 0,
    otherMistakes: 0,
    seen: [],
    ...grid,
  };
  return { tick, ended: false, data: { ...data } };
}

/**
 * One recorded step.
 *
 * @param overrides - fields to change
 */
export function aStep(overrides: Partial<AttemptStepDto> = {}): AttemptStepDto {
  return {
    stepNo: 1,
    observation: [0, 0, 0, 0],
    action: 'FORWARD',
    qValues: [0, 0, 0],
    reward: 0,
    events: [],
    mistakesDelta: 0,
    state: aState({}, 1),
    ...overrides,
  };
}

/** Avatar used by the tests. */
export const AN_AVATAR: AvatarDto = { bodyColor: 'TEAL', eyeStyle: 'ROUND', detail: 'ANTENNA' };

/**
 * One row of a leaderboard table.
 *
 * @param position - place
 * @param alias - player alias
 * @param score - overall score
 */
export function aBoardRow(position: number, alias: string, score: number): LeaderboardRowDto {
  return {
    position,
    participantId: `p-${alias}`,
    alias,
    robotName: `Robot ${alias}`,
    avatar: AN_AVATAR,
    currentStage: 1,
    completedStages: 1,
    overallScore: score,
    stageScores: [],
  };
}

/**
 * Leaderboard with three players, rows deliberately not in place order.
 *
 * @param overrides - fields to change
 */
export function aBoard(overrides: Partial<LeaderboardView> = {}): LeaderboardView {
  const nomination = (position: number, alias: string, value: number) => ({
    position,
    participantId: `p-${alias}`,
    alias,
    robotName: `Robot ${alias}`,
    avatar: AN_AVATAR,
    value,
  });
  return {
    sessionId: 's1',
    version: 3,
    final: false,
    preliminary: true,
    stage: 1,
    generatedAt: '2026-12-10T09:00:00Z',
    overall: [aBoardRow(2, 'Anna', 60), aBoardRow(3, 'Boris', 40), aBoardRow(1, 'Zoya', 80)],
    quality: [nomination(2, 'Anna', 50), nomination(1, 'Zoya', 90)],
    speed: [nomination(1, 'Boris', 70), nomination(2, 'Zoya', 30)],
    ...overrides,
  };
}

/**
 * World of the session with titles for the observations and the actions of `anArchitecture([4, 3, 3])`.
 *
 * @param overrides - fields to change
 */
export function aWorld(overrides: Partial<WorldViewDto> = {}): WorldViewDto {
  return {
    worldKey: 'robotics',
    worldVersion: '1.0.0',
    title: 'Robot',
    description: '',
    type: 'GRID_NAVIGATION',
    observations: ['obs0', 'obs1', 'obs2', 'obs3'].map((key, i) => ({
      key,
      title: `Датчик ${String(i + 1)}`,
      description: '',
      min: 0,
      max: 1,
      base: true,
    })),
    actions: ['act0', 'act1', 'act2'].map((key, i) => ({ key, title: `Хід ${String(i + 1)}`, description: '' })),
    levels: [1, 2].map((stageNo) => ({
      stageNo,
      name: `Level ${String(stageNo)}`,
      maxAttempts: 3,
      tickLimit: 50,
      tickIntervalMs: 400,
      baseObservationKeys: [],
      allowedArchitectures: [],
      weightsEditable: true,
      allowedStrategies: [],
      theoreticalMinTicks: 8,
      scene: {},
    })),
    scoring: {} as WorldViewDto['scoring'],
    strategies: [],
    weightStep: 0.05,
    cta: null,
    ...overrides,
  };
}

/**
 * Session snapshot with the given version.
 *
 * @param version - `SessionSnapshot.version`
 */
export function aSession(version: number): SessionSnapshot {
  return {
    id: 's1',
    code: 'ABC234',
    status: 'ACTIVE',
    stage: 1,
    paused: false,
    pauseMessage: null,
    version,
    worldKey: 'robotics',
    worldVersion: '1.0.0',
    startedAt: null,
    endedAt: null,
    expiresAt: '2026-12-10T12:00:00Z',
    elapsedMs: 0,
    effectiveElapsedMs: 0,
    serverTime: '2026-12-10T09:00:00Z',
  };
}

let eventCounter = 0;

/** Default payload of an event type; the tests override the fields they judge on. */
function defaultData(type: NeuroRobotEventType, version: number): object {
  switch (type) {
    case 'session.updated':
      return { session: aSession(version), change: 'STARTED' };
    case 'session.paused':
    case 'session.resumed':
      return { session: aSession(version) };
    case 'session.finished':
      return { session: aSession(version), outcome: 'FINISHED' };
    case 'participant.status':
      return { stage: 1, stages: [], change: 'ONLINE' };
    case 'model.updated':
      return { participantId: 'p1', stateVersion: 1, modelId: 'm1', revision: 1, stageNo: 1 };
    case 'training.progress':
      return { participantId: 'p1', jobId: 'j1', status: 'RUNNING', requestedEpisodes: 100, completedEpisodes: 5 };
    case 'training.finished':
      return { participantId: 'p1', stateVersion: 1, refundedAmount: 0, walletBalance: 10 };
    case 'attempt.step':
      return { participantId: 'p1', attemptId: 'a1', stageNo: 1, attemptNo: 1, step: aStep() };
    case 'attempt.finished':
      return { participantId: 'p1', stateVersion: 1, newBest: false, coinsEarned: 0, walletBalance: 10, stages: [] };
    case 'leaderboard.updated':
      return aBoard({ version: 1 });
    case 'presentation.updated':
      return { slideIndex: null, version };
  }
}

/**
 * An event of the realtime contract with a fresh unique id.
 *
 * @param type - event name
 * @param sessionVersion - `sessionVersion` of the envelope
 * @param data - fields of the payload to change
 * @param id - fixed id, to build duplicates
 */
export function anEvent<T extends NeuroRobotEventType>(
  type: T,
  sessionVersion: number,
  data: Partial<EventOf<T>['data']> = {},
  id?: string,
): EventOf<T> {
  eventCounter += 1;
  return {
    id: id ?? `event-${String(eventCounter)}`,
    type,
    at: '2026-12-10T09:00:00Z',
    sessionVersion,
    data: { ...defaultData(type, sessionVersion), ...data },
  } as unknown as EventOf<T>;
}

/**
 * Moves a range input. user-event cannot drive `type="range"` (it has no text to type), so this one
 * helper uses `fireEvent.change`; every other interaction in the ui-kit tests goes through user-event.
 *
 * @param slider - the range input
 * @param value - the new value
 */
export function moveSlider(slider: HTMLElement, value: number): void {
  fireEvent.change(slider, { target: { value: String(value) } });
}
