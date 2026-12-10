/**
 * JSON shapes of the GRID_NAVIGATION world, copied verbatim from
 * docs/contracts/robotics-world-v1.md (section 16). `scene` and `EnvironmentStateDto.data` are
 * open objects in the OpenAPI contract; these are their shapes for the robotics world.
 */

/** Direction the robot faces. */
export type Heading = 'N' | 'E' | 'S' | 'W';

/** One cell of the grid. */
export interface GridCell {
  x: number;
  y: number;
}

/** Render data of a level's scored variant. */
export interface GridScene {
  width: number;
  height: number;
  /** The map as text rows without spaces, using the legend of section 1. */
  rows: string[];
  start: { x: number; y: number; heading: Heading };
  goal: GridCell;
  walls: GridCell[];
  hazards: GridCell[];
  /** Bonus cells with their stable ids, in reading order (`b1`, `b2`, ...). */
  bonuses: Array<{ id: string; x: number; y: number }>;
}

/** `EnvironmentStateDto.data` of this world. */
export interface GridState {
  mode: 'TRAINING' | 'SCORED';
  x: number;
  y: number;
  heading: Heading;
  /** Ids of the bonuses collected so far, in the order they were collected. */
  collectedBonusIds: string[];
  /** Cell indexes (`y * width + x`) in the order they were first entered; the start cell is first. */
  visited: number[];
  /** Mistake counters of the run so far. */
  collisions: number;
  dangerousDecisions: number;
  otherMistakes: number;
  /**
   * SCORED mode only, otherwise empty: codes of the full states the run has been in, for the loop rule.
   * Code = ((y * width + x) * 4 + headingIndex) * 2^bonusCount + bonusMask, where bit i of bonusMask is
   * set when bonus number i + 1 is collected.
   */
  seen: number[];
}
