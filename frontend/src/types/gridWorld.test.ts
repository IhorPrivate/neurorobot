import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';

import { describe, expect, it } from 'vitest';

import type { GridScene, GridState } from './gridWorld';

/** The lines of an interface, from its opening line to the first line `}`, without `export `. */
function interfaceLines(source: string, name: string): string[] {
  const lines = source.split('\n').map((line) => line.replace(/^export /, ''));
  const from = lines.indexOf(`interface ${name} {`);
  const to = lines.indexOf('}', from);
  if (from < 0 || to < 0) throw new Error(`no interface ${name}`);
  return lines.slice(from, to + 1);
}

const scene: GridScene = {
  width: 2,
  height: 1,
  rows: ['SG'],
  start: { x: 0, y: 0, heading: 'E' },
  goal: { x: 1, y: 0 },
  walls: [],
  hazards: [],
  bonuses: [],
};

describe('gridWorld', () => {
  // red when: a key of GridScene or GridState differs from section 16 of the world contract (`practiceScenes` renamed)
  it('F03 GridScene and GridState equal section 16 of the contract, and the 1.1.0 keys satisfy the types', () => {
    const contract = readFileSync(resolve(import.meta.dirname, '../../../docs/contracts/robotics-world-v1.md'), 'utf8');
    const types = readFileSync(resolve(import.meta.dirname, 'gridWorld.ts'), 'utf8');

    for (const name of ['GridScene', 'GridState']) expect(interfaceLines(types, name), name).toEqual(interfaceLines(contract, name));

    const level4: GridScene = { ...scene, goalSensorRange: 4 };
    const level5: GridScene = { ...scene, practiceScenes: [scene, scene] };
    const practice: GridState = {
      mode: 'TRAINING',
      x: 0,
      y: 0,
      heading: 'E',
      collectedBonusIds: [],
      visited: [0],
      collisions: 0,
      dangerousDecisions: 0,
      otherMistakes: 0,
      seen: [],
      map: 2,
    };
    expect([level4.goalSensorRange, level5.practiceScenes?.length, practice.map]).toEqual([4, 2, 2]);
  });
});
