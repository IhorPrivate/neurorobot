import { describe, expect, it } from 'vitest';

import { anArchitecture } from '@/test/uiKitBuilders';

import { centredBox, distanceToSegment, overlapArea, pickTarget, placeLabels, textWidth } from './graphGeometry';
import { computeLayout, INPUT_RADIUS, neuronTitle, SELECTABLE_RADIUS } from './networkLayout';

const SIZE = { width: 360, height: 280 };
const layout = computeLayout(anArchitecture([4, 3]), SIZE, neuronTitle({ observationTitle: (k) => k, actionTitle: (k) => k }));
const nodeBoxes = layout.nodes.map((n) => {
  const r = n.layer === 0 ? INPUT_RADIUS : SELECTABLE_RADIUS;
  return { x: n.x - r - 2, y: n.y - r - 2, width: 2 * r + 4, height: 2 * r + 4 };
});
const width = textWidth('+0,7');
const spots = () => placeLabels(layout.edges, layout.edges.map(() => width), nodeBoxes, SIZE);

describe('graphGeometry', () => {
  // Red when every label sits at the midpoint of its edge: for [4,3] the midpoints coincide and labels overlap.
  it('T61 placeLabels for [4,3]: no two labels overlap, none covers a node, each sits on its own edge, all clear; deterministic; helpers', () => {
    const placed = spots();
    const boxes = placed.map((s) => centredBox(s.x, s.y, width));

    expect(placed.every((s) => s.clear)).toBe(true);
    boxes.forEach((a, i) => {
      boxes.slice(i + 1).forEach((b) => {
        expect(overlapArea(a, b)).toBeLessThan(0.5);
      });
      nodeBoxes.forEach((node) => {
        expect(overlapArea(a, node)).toBeLessThan(0.5);
      });
    });
    placed.forEach((s, i) => {
      const edge = layout.edges[i];
      expect(edge === undefined ? Number.NaN : distanceToSegment(s.x, s.y, edge)).toBeLessThan(0.01);
    });
    expect(spots()).toEqual(placed);

    const blocked = placeLabels([{ x1: 0, y1: 50, x2: 100, y2: 50 }], [12], [{ x: -10, y: 0, width: 200, height: 100 }], { width: 200, height: 100 });
    expect(blocked[0]?.clear).toBe(false);

    const outer = { x: 0, y: 0, width: 20, height: 20 };
    expect(overlapArea(outer, { x: 30, y: 0, width: 5, height: 5 })).toBe(0);
    expect(overlapArea(outer, { x: 5, y: 5, width: 4, height: 6 })).toBe(24);
    expect(distanceToSegment(13, 4, { x1: 0, y1: 0, x2: 10, y2: 0 })).toBe(5);
    expect(distanceToSegment(3, 4, { x1: 5, y1: 0, x2: 5, y2: 0 })).toBe(Math.hypot(2, 4));
    expect(textWidth('+0,70 → +0,20')).toBeGreaterThan(textWidth('+0,7'));
  });

  // Red when the last edge within reach wins instead of the nearest one.
  it('T62 pickTarget: node first, nearest edge, label counts as very near, nothing beyond reach, every [4,3] label picks its own edge', () => {
    const far = { x: 1000, y: 1000, width: 10, height: 10 };
    const line = (y: number) => ({ x1: 0, y1: y, x2: 200, y2: y });
    const node = [{ key: 'n1', x: 100, y: 100, r: 20 }];

    expect(pickTarget(105, 100, node, [{ key: 'e1', segment: line(100), label: far }])).toBe('n1');
    // N2: a node that is not selectable stops the search too: nothing is selected, not its edge.
    expect(pickTarget(105, 100, [{ key: null, x: 100, y: 100, r: 20 }], [{ key: 'e1', segment: line(100), label: far }])).toBeNull();
    expect(pickTarget(100, 60, [], [{ key: 'A', segment: line(50), label: far }, { key: 'B', segment: line(75), label: far }])).toBe('A');
    const labelOfA = { x: 80, y: 44, width: 40, height: 16 };
    const edges = (label: typeof labelOfA) => [
      { key: 'A', segment: line(50), label },
      { key: 'B', segment: line(62), label: far },
    ];
    expect(pickTarget(100, 59, [], edges(labelOfA))).toBe('A');
    expect(pickTarget(100, 59, [], edges(far))).toBe('B');
    expect(pickTarget(100, 150, [], edges(far))).toBeNull();

    const placed = spots();
    const pickEdges = layout.edges.map((e, i) => ({
      key: `${String(e.to)}-${String(e.from)}`,
      segment: e,
      label: centredBox(placed[i]?.x ?? 0, placed[i]?.y ?? 0, width),
    }));
    const picked = pickEdges.filter((e) => pickTarget(e.label.x + e.label.width / 2, e.label.y + e.label.height / 2, [], pickEdges) === e.key);
    expect(picked).toHaveLength(12);
  });
});
