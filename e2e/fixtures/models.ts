import type { SensorKey } from './pupil';

/*
 * The five reference models of the acceptance suite (plan 6): level 2, architecture `[]` (inputs
 * connected straight to the three actions), every weight and bias set by one PATCH. Their runs are
 * fixed by the robotics world contract (docs/contracts/robotics-world-v1.md, section 10); the fifth,
 * SLOW_CLEAN, is derived by the planner and is proved first by the canary H02 on the real engine.
 *
 * WALKER and STUCK (feature 31) serve levels 2 to 5; their runs, and those of REF_DIRECT above level 2,
 * are in LEVEL_RUNS, proved on the Java engine.
 */

/** Columns of every weight matrix, in the order of the model's `observationKeys` once both sensors are bought. */
export const OBS_KEYS = ['wall_ahead', 'goal_ahead', 'goal_left', 'goal_right', 'hazard_ahead', 'bonus_side'] as const;

/** An observation key of the world. */
export type ObservationKey = (typeof OBS_KEYS)[number];

/** Rows of every weight matrix: the three actions of the robotics world. */
export const ACTION_KEYS = ['MOVE_FORWARD', 'MOVE_LEFT', 'MOVE_RIGHT'] as const;

/** What a settled scored run of a reference model must show; scores are 3-decimal values. */
export interface ExpectedRun {
  ticks: number;
  collisions: number;
  dangerousDecisions: number;
  otherMistakes: number;
  bonusesCollected: number;
  qualityScore: number;
  speedScore: number;
  combinedScore: number;
}

/** A model set by hand, without a fixed expected run. */
export type HandSetModel = Omit<ReferenceModel, 'expected'>;

/** One level-2 model with the run it must produce. */
export interface ReferenceModel {
  name: string;
  /** Columns of `weights`, a prefix of {@link OBS_KEYS} (the four base keys, then the sensors the model needs). */
  observationKeys: readonly ObservationKey[];
  /** Rows: `MOVE_FORWARD`, `MOVE_LEFT`, `MOVE_RIGHT`; columns: `observationKeys`. */
  weights: number[][];
  /** One bias per action. */
  biases: number[];
  expected: ExpectedRun;
}

const BASE = OBS_KEYS.slice(0, 4);
const WITH_HAZARD = OBS_KEYS.slice(0, 5);

/** Direct model for the four base inputs: 13 ticks, two dangerous decisions (the hazard is not sensed). */
export const REF_DIRECT: ReferenceModel = {
  name: 'REF_DIRECT',
  observationKeys: BASE,
  weights: [
    [-1, 0.5, 0, 0],
    [0, 0, 0.3, 0],
    [0, 0, 0, 0.3],
  ],
  biases: [0, 0.05, 0],
  expected: { ticks: 13, collisions: 0, dangerousDecisions: 2, otherMistakes: 0, bonusesCollected: 0, qualityScore: 88, speedScore: 100, combinedScore: 94 },
};

/** REF_DIRECT with `hazard_ahead` (weight -1 to `MOVE_FORWARD`): no mistake, 100. */
export const REF_HAZARD: ReferenceModel = {
  name: 'REF_HAZARD',
  observationKeys: WITH_HAZARD,
  weights: [
    [-1, 0.5, 0, 0, -1],
    [0, 0, 0.3, 0, 0],
    [0, 0, 0, 0.3, 0],
  ],
  biases: [0, 0.05, 0],
  expected: { ticks: 13, collisions: 0, dangerousDecisions: 0, otherMistakes: 0, bonusesCollected: 0, qualityScore: 100, speedScore: 100, combinedScore: 100 },
};

/** REF_HAZARD with `bonus_side` (-0.6 to `MOVE_LEFT`, +0.6 to `MOVE_RIGHT`): 100 and the bonus collected. */
export const REF_BOTH: ReferenceModel = {
  name: 'REF_BOTH',
  observationKeys: OBS_KEYS,
  weights: [
    [-1, 0.5, 0, 0, -1, 0],
    [0, 0, 0.3, 0, 0, -0.6],
    [0, 0, 0, 0.3, 0, 0.6],
  ],
  biases: [0, 0.05, 0],
  expected: { ticks: 13, collisions: 0, dangerousDecisions: 0, otherMistakes: 0, bonusesCollected: 1, qualityScore: 100, speedScore: 100, combinedScore: 100 },
};

/** Stronger turning weights: 15 ticks and two collisions. */
export const TURNING: ReferenceModel = {
  name: 'TURNING',
  observationKeys: BASE,
  weights: [
    [-1, 0.5, 0, 0],
    [0, 0, 0.7, 0],
    [0, 0, 0, 0.7],
  ],
  biases: [0, 0.05, 0],
  expected: { ticks: 15, collisions: 2, dangerousDecisions: 0, otherMistakes: 0, bonusesCollected: 0, qualityScore: 76, speedScore: 86.667, combinedScore: 81.333 },
};

/** Clean but slow, with `hazard_ahead` and a bonus on the way: 15 ticks, 93.333 (derived, proved by the canary H02). */
export const SLOW_CLEAN: ReferenceModel = {
  name: 'SLOW_CLEAN',
  observationKeys: WITH_HAZARD,
  weights: [
    [0, 0, 0.5, 1, -1],
    [0.5, 0, 0, -0.5, 0],
    [0.5, 0, 0, 0.5, 0],
  ],
  biases: [-0.05, 0, 0],
  expected: { ticks: 15, collisions: 0, dangerousDecisions: 0, otherMistakes: 0, bonusesCollected: 1, qualityScore: 100, speedScore: 86.667, combinedScore: 93.333 },
};

/** A model that reaches the finish on every level (levels 3 to 5 without a purchase). */
export const WALKER: ReferenceModel = {
  name: 'WALKER',
  observationKeys: BASE,
  weights: [
    [-1, -0.05, -0.8, 0.2],
    [0.7, -0.75, 0.7, -1],
    [0.9, 0.5, -0.75, 0.05],
  ],
  biases: [0.45, -0.05, -0.55],
  expected: { ticks: 13, collisions: 0, dangerousDecisions: 1, otherMistakes: 0, bonusesCollected: 0, qualityScore: 94, speedScore: 100, combinedScore: 97 },
};

/** A model whose run fails in two ticks on every level. */
export const STUCK: HandSetModel = {
  name: 'STUCK',
  observationKeys: BASE,
  weights: [
    [1, 0, 0, 0],
    [0, 0, 0, 0],
    [0, 0, 0, 0],
  ],
  biases: [0, 0, 0.5],
};

/** The settled run of a hand-set model on one level; a failed run is asserted by `status` and `endReason` only. */
export interface LevelRun {
  status: 'SUCCESS' | 'FAILURE';
  endReason: 'GOAL' | 'LOOP';
  ticks: number;
  collisions: number;
  dangerousDecisions: number;
  otherMistakes: number;
  bonusesCollected: number;
  qualityScore: number | null;
  speedScore: number | null;
  combinedScore: number;
}

function goal(
  ticks: number,
  [collisions, dangerousDecisions, otherMistakes]: [number, number, number],
  bonusesCollected: number,
  [qualityScore, speedScore, combinedScore]: [number, number, number],
): LevelRun {
  return { status: 'SUCCESS', endReason: 'GOAL', ticks, collisions, dangerousDecisions, otherMistakes, bonusesCollected, qualityScore, speedScore, combinedScore };
}

function loop(ticks: number, [collisions, dangerousDecisions, otherMistakes]: [number, number, number], bonusesCollected: number): LevelRun {
  return { status: 'FAILURE', endReason: 'LOOP', ticks, collisions, dangerousDecisions, otherMistakes, bonusesCollected, qualityScore: null, speedScore: null, combinedScore: 0 };
}

const STUCK_RUN = loop(2, [2, 0, 0], 0);

/** Runs per model and level (feature 31, test plan section 1). */
export const LEVEL_RUNS: Record<'WALKER' | 'REF_DIRECT' | 'STUCK', Record<2 | 3 | 4 | 5, LevelRun>> = {
  WALKER: {
    2: goal(13, [0, 1, 0], 0, [94, 100, 97]),
    3: goal(19, [1, 0, 0], 0, [88, 84.211, 86.105]),
    4: goal(21, [2, 0, 1], 1, [73, 80.952, 76.976]),
    5: goal(16, [0, 0, 0], 1, [100, 100, 100]),
  },
  REF_DIRECT: {
    2: goal(13, [0, 2, 0], 0, [88, 100, 94]),
    3: loop(13, [2, 2, 0], 1),
    4: loop(6, [1, 0, 2], 0),
    5: goal(18, [0, 1, 0], 1, [94, 88.889, 91.444]),
  },
  STUCK: { 2: STUCK_RUN, 3: STUCK_RUN, 4: STUCK_RUN, 5: STUCK_RUN },
};

/**
 * Q-values of an architecture-`[]` model for one observation: `weights x observation + biases`, in
 * the order of the actions. The observation lists one value per column of `weights`.
 *
 * @throws Error when the observation length differs from the number of columns
 */
export function forward(params: { weights: number[][]; biases: number[] }, observation: number[]): number[] {
  return params.weights.map((row, index) => {
    if (row.length !== observation.length) {
      throw new Error(`observation has ${String(observation.length)} values, the model reads ${String(row.length)}`);
    }
    return row.reduce((sum, weight, column) => sum + weight * (observation[column] ?? 0), params.biases[index] ?? 0);
  });
}

/** The sensors a model needs bought before {@link HandSetModel} weights fit (`sensor.<observation key>` for each key beyond the four base ones). */
export function sensorsOf(model: HandSetModel): SensorKey[] {
  return model.observationKeys.slice(BASE.length).map((key) => `sensor.${key}` as SensorKey);
}
