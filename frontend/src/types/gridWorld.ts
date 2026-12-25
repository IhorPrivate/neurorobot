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

/** Render data of a level's scored variant, or of one practice map inside `practiceScenes`. */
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
  /**
   * Version 1.1.0, level 4 only: the goal sensors read 0 while the Manhattan distance to `goal` is
   * greater than this number (section 4). Absent: no range.
   */
  goalSensorRange?: number;
  /**
   * Version 1.1.0, level 5 only: the practice maps of training in their order (practice map 1, then
   * 2; section 9), each with the eight keys above and without `practiceScenes`. Absent: training
   * runs on this map.
   */
  practiceScenes?: GridScene[];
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
  /**
   * Version 1.1.0: the map the state is on. 0 or absent: the scored map; 1 or 2: the practice map
   * of that number (TRAINING mode on level 5 only). The adapter leaves the key out on the scored
   * map, so the states of levels 1 to 4 and every scored state keep their 1.0.0 shape.
   */
  map?: number;
}
