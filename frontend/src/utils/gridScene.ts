import type { GridCell, GridScene, GridState, Heading } from '@/types';

const HEADINGS: readonly string[] = ['N', 'E', 'S', 'W'];

const isRecord = (x: unknown): x is Record<string, unknown> => typeof x === 'object' && x !== null && !Array.isArray(x);
const isCount = (x: unknown): x is number => typeof x === 'number' && Number.isInteger(x) && x >= 0;
const isHeading = (x: unknown): x is Heading => typeof x === 'string' && HEADINGS.includes(x);

/** Reads `{x, y}` inside a `width` x `height` grid; null when it is not such a cell. */
function readCell(x: unknown, width: number, height: number): GridCell | null {
  if (!isRecord(x) || !isCount(x.x) || !isCount(x.y)) return null;
  return x.x < width && x.y < height ? { x: x.x, y: x.y } : null;
}

/** Reads an array of cells; null when any element is not a cell of the grid. */
function readCells(x: unknown, width: number, height: number): GridCell[] | null {
  if (!Array.isArray(x)) return null;
  const cells: GridCell[] = [];
  for (const item of x as unknown[]) {
    const cell = readCell(item, width, height);
    if (cell === null) return null;
    cells.push(cell);
  }
  return cells;
}

/** Reads the practice maps of a scene, each with the eight keys of a map only; null when any of them is not a scene. */
function readPracticeScenes(x: unknown): GridScene[] | null {
  if (!Array.isArray(x)) return null;
  const scenes: GridScene[] = [];
  for (const item of x as unknown[]) {
    const scene = parseGridScene(item);
    if (scene === null) return null;
    const { width, height, rows, start, goal, walls, hazards, bonuses } = scene;
    scenes.push({ width, height, rows, start, goal, walls, hazards, bonuses });
  }
  return scenes;
}

/**
 * Validates the open `scene` object of a level or replay as a `GridScene` (robotics-world-v1.md 16).
 *
 * @param x - `WorldLevelViewDto.scene` or `AttemptReplay.scene`
 * @returns a clean copy of the scene, or null when the shape is wrong
 */
export function parseGridScene(x: unknown): GridScene | null {
  if (!isRecord(x)) return null;
  const { width, height, rows } = x;
  if (!isCount(width) || !isCount(height) || width === 0 || height === 0) return null;
  if (!Array.isArray(rows) || rows.length !== height) return null;
  const rowTexts: string[] = [];
  for (const row of rows as unknown[]) {
    if (typeof row !== 'string' || row.length !== width) return null;
    rowTexts.push(row);
  }

  const start = readCell(x.start, width, height);
  const startRecord = x.start;
  if (start === null || !isRecord(startRecord) || !isHeading(startRecord.heading)) return null;
  const goal = readCell(x.goal, width, height);
  const walls = readCells(x.walls, width, height);
  const hazards = readCells(x.hazards, width, height);
  if (goal === null || walls === null || hazards === null) return null;

  const rawBonuses = x.bonuses;
  if (!Array.isArray(rawBonuses)) return null;
  const bonuses: GridScene['bonuses'] = [];
  for (const item of rawBonuses as unknown[]) {
    const cell = readCell(item, width, height);
    if (cell === null || !isRecord(item) || typeof item.id !== 'string') return null;
    bonuses.push({ id: item.id, ...cell });
  }

  const { goalSensorRange } = x;
  if (goalSensorRange !== undefined && !isCount(goalSensorRange)) return null;
  const practiceScenes = x.practiceScenes === undefined ? undefined : readPracticeScenes(x.practiceScenes);
  if (practiceScenes === null) return null;

  return {
    width,
    height,
    rows: rowTexts,
    start: { ...start, heading: startRecord.heading },
    goal,
    walls,
    hazards,
    bonuses,
    ...(goalSensorRange === undefined ? {} : { goalSensorRange }),
    ...(practiceScenes === undefined ? {} : { practiceScenes }),
  };
}

/**
 * Validates `EnvironmentStateDto.data` as a `GridState` (robotics-world-v1.md 16).
 *
 * @param x - the open `data` object of an environment state
 * @returns the state, or null when the shape is wrong
 */
export function parseGridState(x: unknown): GridState | null {
  if (!isRecord(x)) return null;
  const { mode, heading, collectedBonusIds, visited, seen, map } = x;
  if (mode !== 'TRAINING' && mode !== 'SCORED') return null;
  if (!isCount(x.x) || !isCount(x.y) || !isHeading(heading)) return null;
  if (!isCount(x.collisions) || !isCount(x.dangerousDecisions) || !isCount(x.otherMistakes)) return null;
  if (!Array.isArray(collectedBonusIds) || !(collectedBonusIds as unknown[]).every((id) => typeof id === 'string')) {
    return null;
  }
  if (!Array.isArray(visited) || !(visited as unknown[]).every(isCount)) return null;
  if (!Array.isArray(seen) || !(seen as unknown[]).every(isCount)) return null;
  if (map !== undefined && !isCount(map)) return null;
  return {
    mode,
    x: x.x,
    y: x.y,
    heading,
    collectedBonusIds: collectedBonusIds as string[],
    visited: visited as number[],
    collisions: x.collisions,
    dangerousDecisions: x.dangerousDecisions,
    otherMistakes: x.otherMistakes,
    seen: seen as number[],
    ...(map === undefined ? {} : { map }),
  };
}

/**
 * Cell of a cell index (`y * width + x`).
 *
 * @param index - cell index
 * @param width - columns of the grid
 * @returns the column and row
 */
export function cellOf(index: number, width: number): GridCell {
  return { x: index % width, y: Math.floor(index / width) };
}

/**
 * Clockwise rotation of an avatar drawn facing north.
 *
 * @param heading - robot heading
 * @returns degrees: N 0, E 90, S 180, W 270
 */
export function headingAngle(heading: Heading): number {
  switch (heading) {
    case 'N':
      return 0;
    case 'E':
      return 90;
    case 'S':
      return 180;
    case 'W':
      return 270;
  }
}

/**
 * Path data through the centres of the visited cells. `visited` lists cells in first-entry order,
 * not the route, so two consecutive cells that are not neighbours start a new sub-path (`M`)
 * instead of a line the robot never drove.
 *
 * @param visited - cell indexes in the order they were first entered
 * @param width - columns of the grid
 * @param cell - side of one cell in SVG units
 * @returns the SVG `d` value; empty for no cells
 */
export function pathData(visited: readonly number[], width: number, cell: number): string {
  let previous: GridCell | null = null;
  const parts: Array<{ joined: boolean; point: string }> = [];
  for (const index of visited) {
    const at = cellOf(index, width);
    const joined = previous !== null && Math.abs(previous.x - at.x) + Math.abs(previous.y - at.y) === 1;
    parts.push({ joined, point: `${String((at.x + 0.5) * cell)},${String((at.y + 0.5) * cell)}` });
    previous = at;
  }
  // A cell joined to neither neighbour gets `h0`: the round line cap then draws it as a dot.
  return parts
    .map((part, i) => (part.joined ? `L${part.point}` : parts[i + 1]?.joined === true ? `M${part.point}` : `M${part.point} h0`))
    .join(' ');
}

/**
 * The cell the robot faces.
 *
 * @param x - robot column
 * @param y - robot row
 * @param heading - robot heading
 * @returns the neighbouring cell in the heading direction (may lie outside the grid)
 */
export function aheadCell(x: number, y: number, heading: Heading): GridCell {
  switch (heading) {
    case 'N':
      return { x, y: y - 1 };
    case 'E':
      return { x: x + 1, y };
    case 'S':
      return { x, y: y + 1 };
    case 'W':
      return { x: x - 1, y };
  }
}

/**
 * SVG path of the cells where the goal sensors work: those within `goalSensorRange` (Manhattan) of the goal, walls included.
 *
 * @param scene - the scene of the drawn map
 * @param cell - side of one cell in SVG units
 * @returns one square per cell, rows top to bottom; empty when the scene has no range
 */
export function zonePath(scene: GridScene, cell: number): string {
  const { width, height, goal, goalSensorRange } = scene;
  if (goalSensorRange === undefined || goalSensorRange >= 0) return '';
  const side = String(cell);
  return Array.from({ length: width * height }, (_, index) => cellOf(index, width))
    .filter(({ x, y }) => Math.abs(x - goal.x) + Math.abs(y - goal.y) <= goalSensorRange)
    .map(({ x, y }) => `M${String(x * cell)} ${String(y * cell)}h${side}v${side}h-${side}z`)
    .join('');
}
