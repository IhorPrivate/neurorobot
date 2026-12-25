import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';

import { aPlayerSnapshot, aPlayerWorld, aStageProgress } from '@/test/playerBuilders';
import { aSession } from '@/test/uiKitBuilders';
import type { GridCell, GridScene, PlayerSnapshot, WorldViewDto } from '@/types';

/** The five levels of `docs/contracts/robotics-world-v1.md`: its digest strings (section 3) and manifest names (feature 28 test-plan.md). */

const MARKDOWN = readFileSync(resolve(import.meta.dirname, '../../../docs/contracts/robotics-world-v1.md'), 'utf8');

function levelNames(): string[] {
  const json = /```json\n([\s\S]*?)```/.exec(MARKDOWN)?.[1];
  if (json === undefined) throw new Error('no JSON block in robotics-world-v1.md');
  return (JSON.parse(json) as { levels: Array<{ name: string }> }).levels.map((level) => level.name);
}

/** One scene from the `/`-joined rows: legend `.` free, `#` wall, `!` hazard, `*` bonus, `S` start heading E, `G` goal. */
function sceneOf(joined: string): GridScene {
  const rows = joined.split('/');
  const cells = (glyph: string): GridCell[] => rows.flatMap((row, y) => row.split('').flatMap((c, x) => (c === glyph ? [{ x, y }] : [])));
  const [start] = cells('S');
  const [goal] = cells('G');
  if (start === undefined || goal === undefined) throw new Error(`no start or goal in ${joined}`);
  return {
    width: rows[0]?.length ?? 0,
    height: rows.length,
    rows,
    start: { ...start, heading: 'E' },
    goal,
    walls: cells('#'),
    hazards: cells('!'),
    bonuses: cells('*').map((cell, i) => ({ id: `b${String(i + 1)}`, ...cell })),
  };
}

/**
 * The scene of a level as the server sends it: level 4 with `goalSensorRange`, level 5 with its two practice maps.
 *
 * @param stageNo - 1 to 5
 */
export function levelScene(stageNo: number): GridScene {
  const line = MARKDOWN.split('\n').find((l) => l.startsWith(`robotics|1.1.0|${String(stageNo)}|`));
  if (line === undefined) throw new Error(`no digest string of level ${String(stageNo)}`);
  const parts = line.split('|');
  const range = parts.find((part) => part.startsWith('range-'));
  const practice = parts.find((part) => part.startsWith('practice-'));
  return {
    ...sceneOf(parts[4] ?? ''),
    ...(range === undefined ? {} : { goalSensorRange: Number(range.slice('range-'.length)) }),
    ...(practice === undefined ? {} : { practiceScenes: practice.slice('practice-'.length).split('~').map(sceneOf) }),
  };
}

/** The player world with the five levels of the contract. */
export function aLevelsWorld(): WorldViewDto {
  const base = aPlayerWorld();
  const [first] = base.levels;
  if (first === undefined) throw new Error('no level in the builder world');
  return {
    ...base,
    worldVersion: '1.1.0',
    levels: levelNames().map((name, i) => ({ ...first, stageNo: i + 1, name, scene: { ...levelScene(i + 1) }, allowedStrategies: i === 0 ? ['EXPLORER'] : ['EXPLORER', 'CAUTIOUS', 'REWARD_SEEKER'] })),
  };
}

/**
 * Snapshot of a pupil at a level of an ACTIVE session: the level OPEN, earlier ones CLOSED, later ones LOCKED.
 *
 * @param stageNo - the open level
 * @param overrides - fields to change
 */
export function aLevelsSnapshot(stageNo: number, overrides: Partial<PlayerSnapshot> = {}): PlayerSnapshot {
  return aPlayerSnapshot({
    stage: stageNo,
    session: { ...aSession(5), stage: stageNo },
    stages: [1, 2, 3, 4, 5].map((n) => aStageProgress(n, { status: n < stageNo ? 'CLOSED' : n === stageNo ? 'OPEN' : 'LOCKED' })),
    world: aLevelsWorld(),
    ...overrides,
  });
}
