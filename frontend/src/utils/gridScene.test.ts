import { describe, expect, it } from 'vitest';

import { aScene, aState } from '@/test/uiKitBuilders';

import { aheadCell, cellOf, headingAngle, parseGridScene, parseGridState, pathData } from './gridScene';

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
