import { describe, expect, it } from 'vitest';

import { NETWORK_TEXTS } from '@/constants/networkTexts';
import { anArchitecture, someParameters } from '@/test/uiKitBuilders';

import { computeLayout, idKey, neuronKey, neuronTitle, validateParameters } from './networkLayout';

const SIZE = { width: 360, height: 280 };
const titles = neuronTitle({ observationTitle: (key) => `in:${key}`, actionTitle: (key) => `out:${key}` });

describe('networkLayout', () => {
  // Red when the margin is dropped, so the first column sits on the edge of the drawing.
  it('T04 computeLayout([4,3,3]) gives 10 nodes in 3 columns spaced by the edge count between them, inside the size with a margin', () => {
    const { nodes } = computeLayout(anArchitecture([4, 3, 3]), SIZE, titles);

    expect(nodes).toHaveLength(10);
    const [a = Number.NaN, b = Number.NaN, c = Number.NaN] = [0, 1, 2].map((layer) => nodes.find((n) => n.layer === layer)?.x ?? Number.NaN);
    // Gaps grow with the square root of the edges between two columns (12 and 9 here), so the denser fan gets more room.
    expect((b - a) / (c - b)).toBeCloseTo(Math.sqrt(12) / Math.sqrt(9));
    expect(a).toBe(32);
    expect(c).toBe(SIZE.width - 32);
    nodes.forEach((n) => {
      expect(n.x).toBeGreaterThanOrEqual(16);
      expect(n.x).toBeLessThanOrEqual(SIZE.width - 16);
      expect(n.y).toBeGreaterThanOrEqual(16);
      expect(n.y).toBeLessThanOrEqual(SIZE.height - 16);
    });
  });

  // Red when the edge order is `from`-major, so that the n-th edge no longer matches `values[to * cols + from]`.
  it('T05 edge (layer 0, from 2, to 1) joins input node 2 and hidden node 1; 21 edges; value index is to*cols+from', () => {
    const { nodes, edges } = computeLayout(anArchitecture([4, 3, 3]), SIZE, titles);

    expect(edges).toHaveLength(21);
    const edge = edges.find((e) => e.layer === 0 && e.from === 2 && e.to === 1);
    const source = nodes.find((n) => n.layer === 0 && n.index === 2);
    const target = nodes.find((n) => n.layer === 1 && n.index === 1);
    expect(edge).toMatchObject({ x1: source?.x, y1: source?.y, x2: target?.x, y2: target?.y });
    const firstTensor = edges.filter((e) => e.layer === 0);
    firstTensor.forEach((e, position) => {
      expect(position).toBe(e.to * 4 + e.from);
    });
  });

  // Red when hidden neurons are numbered from 0 or the world titles are not used for inputs and outputs.
  it('T06 labels: inputs and outputs from the title resolver, hidden Н1..Н3', () => {
    const { nodes } = computeLayout(anArchitecture([4, 3, 3]), SIZE, titles);

    const labels = (layer: number): string[] => nodes.filter((n) => n.layer === layer).map((n) => n.label);
    expect(labels(0)).toEqual(['in:obs0', 'in:obs1', 'in:obs2', 'in:obs3']);
    expect(labels(1)).toEqual([1, 2, 3].map((n) => NETWORK_TEXTS.HIDDEN_NEURON.replace('{n}', String(n))));
    expect(labels(2)).toEqual(['out:act0', 'out:act1', 'out:act2']);
  });

  // Red when the values-length check is skipped, or any other shape check.
  it('T07 validateParameters is false when a tensor rows, cols, values length or a bias length mismatch', () => {
    const arch = anArchitecture([4, 3, 3]);
    const good = someParameters(arch);
    const first = good.weights[0];
    if (first === undefined) throw new Error('builder has no tensor');
    const broken = (patch: Partial<typeof first>) => ({ ...good, weights: [{ ...first, ...patch }, ...good.weights.slice(1)] });

    expect(validateParameters(arch, good)).toBe(true);
    expect(validateParameters(arch, broken({ rows: 4 }))).toBe(false);
    expect(validateParameters(arch, broken({ cols: 3 }))).toBe(false);
    expect(validateParameters(arch, broken({ values: first.values.slice(1) }))).toBe(false);
    expect(validateParameters(arch, broken({ values: first.values.map(() => Number.NaN) }))).toBe(false);
    expect(validateParameters(arch, { ...good, biases: [[0.1], ...good.biases.slice(1)] })).toBe(false);
    expect(validateParameters(arch, { ...good, biases: good.biases.map((b) => b.map(() => Number.POSITIVE_INFINITY)) })).toBe(false);
    expect(validateParameters(arch, { ...good, weights: good.weights.slice(1) })).toBe(false);
    expect(validateParameters(anArchitecture([4]), good)).toBe(false);
  });

  // Red when the key of a neuron is taken from the wrong list, or a missing key is not null.
  it('T07b neuronKey: observation key of the input layer, action key of the output layer, null between and beyond', () => {
    const arch = anArchitecture([4, 3, 3]);

    expect(neuronKey(arch, 0, 1)).toBe('obs1');
    expect(neuronKey(arch, 2, 2)).toBe('act2');
    expect(neuronKey(arch, 1, 0)).toBeNull();
    expect(neuronKey(arch, 0, 9)).toBeNull();
    expect(neuronKey(arch, 2, 9)).toBeNull();
    expect(idKey(3, 0, 1)).toBe('3-0-1');
  });

  // Red when a single layer or a single neuron per layer breaks the arithmetic (division by zero, NaN).
  it('T07c computeLayout of one layer and of one neuron per layer gives finite positions', () => {
    const single = computeLayout(anArchitecture([3]), SIZE, titles);
    const chain = computeLayout(anArchitecture([1, 1, 1]), SIZE, titles);

    expect(single.edges).toHaveLength(0);
    expect(single.nodes.map((n) => n.x)).toEqual([180, 180, 180]);
    // A lone neuron sits in the middle of its column's band (below the headings and title line; the output band keeps a line for «Выбрано»).
    expect(chain.nodes.map((n) => n.y)).toEqual([155, 155, 149]);
    [...single.nodes, ...chain.nodes].forEach((n) => {
      expect(Number.isFinite(n.x)).toBe(true);
      expect(Number.isFinite(n.y)).toBe(true);
    });
    expect(chain.edges).toHaveLength(2);
  });

  // Red when an architecture with empty layers or missing layer entries makes the layout throw or give NaN.
  it('T07d computeLayout tolerates zero-unit layers and missing layer entries: no throw, finite positions', () => {
    const arch = anArchitecture([4, 3, 3]);
    const empty = computeLayout(anArchitecture([0, 0]), SIZE, titles);
    const [input, , output] = arch.layers;
    const sparse = (length: number, filled: Array<[number, typeof input]>): typeof arch.layers => {
      const layers = new Array<NonNullable<typeof input>>(length);
      filled.forEach(([i, spec]) => {
        if (spec !== undefined) layers[i] = spec;
      });
      return layers;
    };
    const holes = computeLayout({ ...arch, layers: sparse(4, [[0, input], [2, output]]) }, SIZE, titles);
    const edgeless = computeLayout({ ...arch, layers: sparse(2, [[0, input]]) }, SIZE, titles);

    expect(empty.nodes).toHaveLength(0);
    expect(edgeless.edges).toHaveLength(0);
    [...holes.nodes, ...edgeless.nodes].forEach((n) => {
      expect(Number.isFinite(n.x)).toBe(true);
      expect(Number.isFinite(n.y)).toBe(true);
    });
  });
});
