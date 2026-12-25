import { ROBOT_STATES, UI_TEXTS } from '@/constants/uiTexts';
import type { EnvironmentStateDto, Heading } from '@/types';
import type { RobotState } from '@/types/scene';
import { aheadCell, parseGridState, pathData, zonePath } from '@/utils/gridScene';

import { useGridScene } from './useGridScene';

/** Side of one map cell in SVG units; also the size of the robot drawn on it. */
export const MAP_CELL = 48;

/** Input of `useGameMap`: the props of `GameMap` with their defaults applied. */
export interface UseGameMapInput {
  scene: unknown;
  state: EnvironmentStateDto | null;
  robotState: RobotState;
  showPath: boolean;
  highlightAhead: boolean;
  /** 0 the scored map, n the practice map n; the state's own `map` wins, an unknown number gives the scored map. */
  map: number;
}

/** One marker of the map; `x` and `y` are the top-left corner of its cell in SVG units. */
export interface MapMarker {
  key: string;
  x: number;
  y: number;
  /** Accessible name, also the tooltip text. */
  title: string;
}

/** A bonus cell and whether the robot has collected it. */
export interface BonusMarker extends MapMarker {
  collected: boolean;
}

/** View model of `GameMap`. */
export type GameMapView =
  | { kind: 'invalid'; text: string }
  | {
      kind: 'ready';
      viewBox: string;
      width: number;
      height: number;
      cell: number;
      /** Path data of the grid lines. */
      gridLines: string;
      /** Path data of the zone of the goal sensors; empty when the map has none. */
      zone: string;
      walls: MapMarker[];
      hazards: MapMarker[];
      bonuses: BonusMarker[];
      goal: MapMarker;
      start: MapMarker;
      /** Path data (`d`) of the visited cells, broken where two cells are not neighbours; empty when hidden or shorter than two cells. */
      path: string;
      /** Cell the robot faces, when asked for and inside the grid. */
      ahead: { x: number; y: number } | null;
      robot: { x: number; y: number; heading: Heading; state: RobotState; label: string };
    };

/**
 * Builds everything `GameMap` draws from a scene and an environment state.
 *
 * @param input - scene (validated here), state, robot state and display options
 * @returns the invalid view for a bad scene, otherwise the markers, path and robot pose
 */
export function useGameMap(input: UseGameMapInput): GameMapView {
  const base = useGridScene(input.scene);
  if (base === null) return { kind: 'invalid', text: UI_TEXTS.MAP.MAP_INVALID };

  const grid = input.state === null ? null : parseGridState(input.state.data);
  const mapNo = grid?.map ?? input.map;
  const scene = base.practiceScenes?.[mapNo - 1] ?? base;
  const cell = MAP_CELL;
  const collected = new Set(grid?.collectedBonusIds ?? []);
  const at = (c: { x: number; y: number }): { x: number; y: number } => ({ x: c.x * cell, y: c.y * cell });
  const marker = (key: string, c: { x: number; y: number }, title: string): MapMarker => ({ key, ...at(c), title });

  const pose = grid ?? { x: scene.start.x, y: scene.start.y, heading: scene.start.heading };
  const front = aheadCell(pose.x, pose.y, pose.heading);
  const frontInside = front.x >= 0 && front.y >= 0 && front.x < scene.width && front.y < scene.height;
  const path = input.showPath && grid !== null && grid.visited.length > 1 ? pathData(grid.visited, scene.width, cell) : '';

  const lines: string[] = [];
  for (let x = 0; x <= scene.width; x += 1) lines.push(`M${String(x * cell)} 0V${String(scene.height * cell)}`);
  for (let y = 0; y <= scene.height; y += 1) lines.push(`M0 ${String(y * cell)}H${String(scene.width * cell)}`);

  return {
    kind: 'ready',
    viewBox: `0 0 ${String(scene.width * cell)} ${String(scene.height * cell)}`,
    width: scene.width * cell,
    height: scene.height * cell,
    cell,
    gridLines: lines.join(''),
    zone: zonePath(scene, cell),
    walls: scene.walls.map((w) => marker(`wall-${String(w.x)}-${String(w.y)}`, w, UI_TEXTS.MAP.WALL)),
    hazards: scene.hazards.map((h) => marker(`hazard-${String(h.x)}-${String(h.y)}`, h, UI_TEXTS.MAP.HAZARD)),
    bonuses: scene.bonuses.map((b) => {
      const taken = collected.has(b.id);
      return { ...marker(`bonus-${b.id}`, b, taken ? UI_TEXTS.MAP.BONUS_TAKEN : UI_TEXTS.MAP.BONUS), collected: taken };
    }),
    goal: marker('goal', scene.goal, UI_TEXTS.MAP.GOAL),
    start: marker('start', scene.start, UI_TEXTS.MAP.START),
    path,
    ahead: input.highlightAhead && frontInside ? at(front) : null,
    robot: { ...at(pose), heading: pose.heading, state: input.robotState, label: ROBOT_STATES[input.robotState] },
  };
}
