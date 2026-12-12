import { describe, expect, it } from 'vitest';

import { CHART_PADDING, scalePoints } from './chartScale';

const SIZE = { width: 200, height: 100 };
const parse = (points: string): Array<{ x: number; y: number }> =>
  points.split(' ').map((p) => {
    const [x, y] = p.split(',').map(Number);
    return { x: x ?? Number.NaN, y: y ?? Number.NaN };
  });

describe('chartScale', () => {
  // Red when the y flip is omitted, so the largest value is drawn lowest.
  it('T22b scalePoints: empty series is an empty string, one point is centred, values stay inside the box, larger is higher', () => {
    expect(scalePoints([], SIZE, (v: number) => v)).toBe('');
    expect(parse(scalePoints([5], SIZE, (v: number) => v))).toEqual([{ x: 100, y: 50 }]);

    const [low, high] = parse(scalePoints([0, 10], SIZE, (v: number) => v));
    expect(high?.y).toBeLessThan(low?.y ?? 0);
    [low, high].forEach((p) => {
      expect(p?.x).toBeGreaterThanOrEqual(CHART_PADDING);
      expect(p?.x).toBeLessThanOrEqual(SIZE.width - CHART_PADDING);
      expect(p?.y).toBeGreaterThanOrEqual(CHART_PADDING);
      expect(p?.y).toBeLessThanOrEqual(SIZE.height - CHART_PADDING);
    });
  });

  // Red when a value outside the given domain leaves the box.
  it('T22d scalePoints clamps to a given domain and puts a flat series in the middle', () => {
    const clamped = parse(scalePoints([-5, 5], SIZE, (v: number) => v, { min: 0, max: 1 }));
    const flat = parse(scalePoints([3, 3], SIZE, (v: number) => v));

    expect(clamped[0]?.y).toBe(SIZE.height - CHART_PADDING);
    expect(clamped[1]?.y).toBe(CHART_PADDING);
    expect(flat.map((p) => p.y)).toEqual([50, 50]);
  });
});
