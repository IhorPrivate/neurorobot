/** A straight segment in viewBox units. */
export interface Segment {
  x1: number;
  y1: number;
  x2: number;
  y2: number;
}

/** An axis-aligned box, `x`, `y` its left top corner. */
export interface Box {
  x: number;
  y: number;
  width: number;
  height: number;
}

/** Height of the box of one line of graph text (font size xs, 12 px). */
export const TEXT_BOX_HEIGHT = 16;
/** How far from its centre line a tap still selects an edge, in viewBox units. */
export const EDGE_REACH = 22;
/** Fractions along an edge where its weight label may sit. */
const LABEL_FRACTIONS = Array.from({ length: 33 }, (_v, i) => 0.5 + (i % 2 === 0 ? 1 : -1) * Math.ceil(i / 2) * 0.025);
/** Clearance from other edges above which a label position is not better (a finger is about this wide). */
const CLEARANCE_ENOUGH = 20;

/**
 * Estimated width of one line of graph text at 12 px (system sans-serif): digits, signs, commas,
 * arrows and letters. Over-estimates slightly so that boxes never under-cover the glyphs.
 *
 * @param text - the text
 */
export function textWidth(text: string): number {
  let width = 0;
  for (const char of text) {
    if (char >= '0' && char <= '9') width += 7;
    else if (char === ',' || char === '.' || char === ' ') width += 3.5;
    else if (char === '→') width += 12;
    else width += 7.5;
  }
  return width + 4;
}

/**
 * Box of a text centred on a point.
 *
 * @param x - centre x
 * @param y - centre y
 * @param width - width of the text
 */
export function centredBox(x: number, y: number, width: number): Box {
  return { x: x - width / 2, y: y - TEXT_BOX_HEIGHT / 2, width, height: TEXT_BOX_HEIGHT };
}

/**
 * Area two boxes share.
 *
 * @param a - one box
 * @param b - the other box
 */
export function overlapArea(a: Box, b: Box): number {
  const w = Math.min(a.x + a.width, b.x + b.width) - Math.max(a.x, b.x);
  const h = Math.min(a.y + a.height, b.y + b.height) - Math.max(a.y, b.y);
  return w > 0 && h > 0 ? w * h : 0;
}

/**
 * Distance of a point to a segment.
 *
 * @param x - point x
 * @param y - point y
 * @param s - the segment
 */
export function distanceToSegment(x: number, y: number, s: Segment): number {
  const dx = s.x2 - s.x1;
  const dy = s.y2 - s.y1;
  const length2 = dx * dx + dy * dy;
  const t = length2 === 0 ? 0 : Math.max(0, Math.min(1, ((x - s.x1) * dx + (y - s.y1) * dy) / length2));
  return Math.hypot(x - (s.x1 + t * dx), y - (s.y1 + t * dy));
}

/** Area of a box outside the drawing. */
function outside(box: Box, width: number, height: number): number {
  return box.width * box.height - overlapArea(box, { x: 0, y: 0, width, height });
}

/** Where a label sits and whether it covers nothing. */
export interface LabelSpot {
  x: number;
  y: number;
  /** False when every position along the edge covers another label, a node, a title or the border. */
  clear: boolean;
}

/** Sweeps that move a covering label again once all labels have a first place. */
const REFINE_SWEEPS = 6;

/**
 * Places the weight label of every edge on its own line, at the fraction where it overlaps no other
 * label, node or title and lies farthest from the other edges (so the label is also a tap target).
 * Greedy, widest label first, then a few sweeps that move a label still covering something against all the
 * others; deterministic.
 *
 * @param edges - the drawn edges
 * @param widths - width of each edge's label, same order
 * @param obstacles - boxes the labels must not cover (nodes, titles, headings)
 * @param size - the drawing area
 * @returns the centre of each label, same order
 */
export function placeLabels(
  edges: readonly Segment[],
  widths: readonly number[],
  obstacles: readonly Box[],
  size: { width: number; height: number },
): LabelSpot[] {
  const boxes: Array<Box | null> = edges.map(() => null);
  const spots: LabelSpot[] = edges.map(() => ({ x: 0, y: 0, clear: false }));

  const costOf = (box: Box, index: number): number => {
    let cost = outside(box, size.width, size.height);
    boxes.forEach((other, k) => {
      if (other !== null && k !== index) cost += overlapArea(box, other);
    });
    for (const other of obstacles) cost += overlapArea(box, other);
    // Whole square units: float noise of the areas must not count as covering.
    return Math.round(cost);
  };

  const place = (index: number): void => {
    const edge = edges[index];
    if (edge === undefined) return;
    const width = widths[index] ?? 0;
    let best = { x: 0, y: 0, cost: Number.POSITIVE_INFINITY, clearance: -1 };
    for (const t of LABEL_FRACTIONS) {
      const x = edge.x1 + t * (edge.x2 - edge.x1);
      const y = edge.y1 + t * (edge.y2 - edge.y1);
      const cost = costOf(centredBox(x, y, width), index);
      let clearance = CLEARANCE_ENOUGH;
      for (const other of edges) {
        if (other !== edge) clearance = Math.min(clearance, distanceToSegment(x, y, other));
      }
      if (cost < best.cost || (cost === best.cost && clearance > best.clearance)) best = { x, y, cost, clearance };
    }
    boxes[index] = centredBox(best.x, best.y, width);
    spots[index] = { x: best.x, y: best.y, clear: best.cost === 0 };
  };

  // Widest labels first: they have the fewest free places.
  const order = edges.map((_edge, index) => index).sort((a, b) => (widths[b] ?? 0) - (widths[a] ?? 0));
  for (const index of order) place(index);
  for (let sweep = 0; sweep < REFINE_SWEEPS && spots.some((spot) => !spot.clear); sweep += 1) {
    spots.forEach((spot, index) => {
      if (!spot.clear) place(index);
    });
  }
  // A label moved in a sweep may cover one placed earlier: judge every final box again.
  return spots.map((spot, index) => {
    const box = boxes[index];
    return box === null || box === undefined ? spot : { ...spot, clear: costOf(box, index) === 0 };
  });
}

/** Something a tap can select. */
export interface PickArea {
  key: string;
}

/**
 * What a tap at a point selects: a node whose circle holds it (nothing for a node that is not
 * selectable, so a tap on an input neuron never opens one of its connections), else the nearest edge within
 * `EDGE_REACH`, where a point on an edge's label box counts as a quarter of its distance to the
 * label centre; null when nothing is near.
 * Replaces "the last drawn hit line wins", so every edge can be tapped on its own line and label.
 *
 * @param x - point x in viewBox units
 * @param y - point y in viewBox units
 * @param nodes - every node; `key` null for one that is not selectable (a tap on it selects nothing)
 * @param edges - selectable edges with their label boxes
 */
export function pickTarget(
  x: number,
  y: number,
  nodes: ReadonlyArray<{ key: string | null; x: number; y: number; r: number }>,
  edges: ReadonlyArray<PickArea & { segment: Segment; label: Box }>,
): string | null {
  for (const node of nodes) {
    if (Math.hypot(x - node.x, y - node.y) <= node.r) return node.key;
  }
  let nearest: string | null = null;
  let distance = EDGE_REACH;
  for (const edge of edges) {
    const { label } = edge;
    const onLabel = x >= label.x && x <= label.x + label.width && y >= label.y && y <= label.y + label.height;
    // A tap on a label counts as very near its edge; overlapping labels split by their centres.
    const toLabel = onLabel ? Math.hypot(x - (label.x + label.width / 2), y - (label.y + label.height / 2)) / 4 : Number.POSITIVE_INFINITY;
    const d = Math.min(distanceToSegment(x, y, edge.segment), toLabel);
    if (d <= distance) {
      distance = d;
      nearest = edge.key;
    }
  }
  return nearest;
}
