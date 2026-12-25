import { describe, expect, it } from 'vitest';

import { levelScene } from '@/test/levelsFixtures';
import { aScene, aState } from '@/test/uiKitBuilders';

import { aheadCell, cellOf, headingAngle, parseGridScene, parseGridState, pathData, zonePath } from './gridScene';

describe('gridScene', () => {
  // Red when the parser asks for a field the contract does not have.
  it('T16 parseGridScene accepts the builder scene; parseGridState accepts a valid state', () => {
    expect(parseGridScene(aScene())).toEqual(aScene());
    const state = aState({ x: 2, y: 3, heading: 'W', visited: [20, 15], collectedBonusIds: ['b1'] });
    expect(parseGridState(state.data)).toMatchObject({ x: 2, y: 3, heading: 'W', visited: [20, 15], collectedBonusIds: ['b1'] });
  });

  // Red when the bounds check of a cell is dropped.
  it('T17 parseGridScene returns null for missing rows, a cell outside width/height, heading X and a non-object', () => {
    const scene = aScene();
    const { rows: _rows, ...withoutRows } = scene;

    expect(parseGridScene(withoutRows)).toBeNull();
    expect(parseGridScene({ ...scene, walls: [{ x: 5, y: 0 }] })).toBeNull();
    expect(parseGridScene({ ...scene, hazards: [{ x: 0, y: 5 }] })).toBeNull();
    expect(parseGridScene({ ...scene, start: { x: 0, y: 4, heading: 'X' } })).toBeNull();
    [null, 'scene', 7, [], undefined].forEach((value) => {
      expect(parseGridScene(value)).toBeNull();
    });
  });

  // Red when a field of the scene is accepted in a wrong shape.
  it('T17b parseGridScene returns null for a row of the wrong length, a bad bonus, a bad goal and zero size', () => {
    const scene = aScene();

    expect(parseGridScene({ ...scene, rows: ['....', ...scene.rows.slice(1)] })).toBeNull();
    expect(parseGridScene({ ...scene, rows: [7, ...scene.rows.slice(1)] })).toBeNull();
    expect(parseGridScene({ ...scene, rows: scene.rows.slice(1) })).toBeNull();
    expect(parseGridScene({ ...scene, bonuses: [{ x: 1, y: 1 }] })).toBeNull();
    expect(parseGridScene({ ...scene, bonuses: [{ id: 'b1', x: 9, y: 1 }] })).toBeNull();
    expect(parseGridScene({ ...scene, bonuses: 'none' })).toBeNull();
    expect(parseGridScene({ ...scene, goal: { x: -1, y: 0 } })).toBeNull();
    expect(parseGridScene({ ...scene, walls: 'none' })).toBeNull();
    expect(parseGridScene({ ...scene, width: 0 })).toBeNull();
    expect(parseGridScene({ ...scene, start: null })).toBeNull();
  });

  // Red when the state parser accepts a field in a wrong shape.
  it('T17c parseGridState returns null for a bad mode, heading, counter, list or non-object', () => {
    const data = aState().data;

    expect(parseGridState({ ...data, mode: 'PLAY' })).toBeNull();
    expect(parseGridState({ ...data, heading: 'Q' })).toBeNull();
    expect(parseGridState({ ...data, x: -1 })).toBeNull();
    expect(parseGridState({ ...data, collisions: 'many' })).toBeNull();
    expect(parseGridState({ ...data, collectedBonusIds: [1] })).toBeNull();
    expect(parseGridState({ ...data, collectedBonusIds: 'b1' })).toBeNull();
    expect(parseGridState({ ...data, visited: ['a'] })).toBeNull();
    expect(parseGridState({ ...data, seen: null })).toBeNull();
    expect(parseGridState(null)).toBeNull();
  });

  // Red when x and y are swapped in `cellOf`, or an angle or a direction is wrong.
  it('T18 cellOf(7, 5) is (2,1); headingAngle N0 E90 S180 W270; aheadCell per heading; pathData in visited order', () => {
    expect(cellOf(7, 5)).toEqual({ x: 2, y: 1 });
    expect([headingAngle('N'), headingAngle('E'), headingAngle('S'), headingAngle('W')]).toEqual([0, 90, 180, 270]);
    expect(aheadCell(2, 2, 'N')).toEqual({ x: 2, y: 1 });
    expect(aheadCell(2, 2, 'E')).toEqual({ x: 3, y: 2 });
    expect(aheadCell(2, 2, 'S')).toEqual({ x: 2, y: 3 });
    expect(aheadCell(2, 2, 'W')).toEqual({ x: 1, y: 2 });
    expect(pathData([0, 1, 6], 5, 10)).toBe('M5,5 L15,5 L15,15');
    expect(pathData([], 5, 10)).toBe('');
  });

  // Red when every visited cell is joined with a line, drawing a jump the robot never made.
  it('T18b pathData of the level-2 route with a revisit starts a new sub-path at the jump', () => {
    expect(pathData([42, 43, 44, 37, 36, 45], 7, 10)).toBe('M5,65 L15,65 L25,65 L25,55 L15,55 M35,65 h0');
    // N3: a lone cell is drawn as a dot (`h0` with the round cap), also when it is the first or the only one.
    expect(pathData([0, 2, 3], 5, 10)).toBe('M5,5 h0 M25,5 L35,5');
    expect(pathData([7], 5, 10)).toBe('M25,15 h0');
  });
});

describe('gridScene of version 1.1.0', () => {
  // Red when `goalSensorRange` is left out of the returned object, or an invalid optional key is accepted.
  it("U04 parseGridScene keeps goalSensorRange 4 and two practiceScenes of eight keys each; a 1.0.0 scene gets neither key; a wrong range, a non-array or a short practice row give null", () => {
    expect(parseGridScene(levelScene(4))?.goalSensorRange).toBe(4);
    const practice = parseGridScene(levelScene(5))?.practiceScenes ?? [];
    expect(practice).toHaveLength(2);
    for (const scene of practice) {
      expect(Object.keys(scene).sort()).toEqual(['bonuses', 'goal', 'hazards', 'height', 'rows', 'start', 'walls', 'width']);
    }
    const old = parseGridScene(aScene());
    expect(old).not.toBeNull();
    expect('goalSensorRange' in (old ?? {})).toBe(false);
    expect('practiceScenes' in (old ?? {})).toBe(false);
    expect(old).toEqual(aScene());
    for (const goalSensorRange of [-1, 1.5, '4']) {
      expect(parseGridScene({ ...aScene(), goalSensorRange }), String(goalSensorRange)).toBeNull();
    }
    expect(parseGridScene({ ...aScene(), practiceScenes: 'maps' })).toBeNull();
    expect(parseGridScene({ ...aScene(), practiceScenes: [{ ...aScene(), rows: ['....', '.1.2.', '..#..', '...H.', 'S....'] }] })).toBeNull();
  });

  // Red when `map` is not copied into the state.
  it("U05 parseGridState keeps map 2, leaves the key out when absent, gives null for map -1 and '1'", () => {
    const { data } = aState();

    expect(parseGridState({ ...data, map: 2 })?.map).toBe(2);
    const scored = parseGridState(data);
    expect(scored).not.toBeNull();
    expect('map' in (scored ?? {})).toBe(false);
    expect(parseGridState({ ...data, map: -1 })).toBeNull();
    expect(parseGridState({ ...data, map: '1' })).toBeNull();
  });

  // Red when `<=` becomes `<` in `zonePath`: the cells at distance 4 drop out.
  it("U06 zonePath(level 4, 48) has one square for each of the 15 cells within 4 of the goal; a scene without a range gives ''", () => {
    const rows: ReadonlyArray<readonly [number, number]> = [[6, 0], [7, 1], [8, 2], [9, 3], [10, 4]];
    const squares = rows.flatMap(([from, y]) => Array.from({ length: 11 - from }, (_v, i) => `M${String((from + i) * 48)} ${String(y * 48)}h48v48h-48z`));

    const path = zonePath(levelScene(4), 48);

    const parts = path.match(/M[^z]*z/g) ?? [];
    expect(parts).toHaveLength(15);
    expect(parts[0]).toBe('M288 0h48v48h-48z');
    expect(parts.at(-1)).toBe('M480 192h48v48h-48z');
    expect(parts.some((part) => part.startsWith('M240 0'))).toBe(false);
    expect(path).toBe(squares.join(''));
    expect(zonePath(levelScene(3), 48)).toBe('');
  });
});
