import { describe, expect, it } from 'vitest';

import { anArchitecture, aTrace, someParameters } from '@/test/uiKitBuilders';

import { activate, edgeMath, mathLine, neuronMath, topContributions } from './contribution';

const arch = anArchitecture([4, 3, 3]);

describe('contribution', () => {
  // Red when the bias term is left out of the line.
  it('T08 mathLine of inputs 1,1 weights 0.7,-0.5 bias 0 is "1 × (+0,70) + 1 × (−0,50) = +0,20"; the bias term shows when not 0', () => {
    const terms = [
      { input: 1, weight: 0.7, contribution: 0.7 },
      { input: 1, weight: -0.5, contribution: -0.5 },
    ];

    expect(mathLine(terms, 0, 0.2)).toBe('1 × (+0,70) + 1 × (−0,50) = +0,20');
    expect(mathLine(terms, 0.1, 0.3)).toBe('1 × (+0,70) + 1 × (−0,50) + (+0,10) = +0,30');
  });

  // Red when `weight` is returned as the contribution (input 0.5 makes them differ).
  it('T09 edgeMath and neuronMath read input, weight, contribution, weightedSum and activation from the trace; null when missing', () => {
    const parameters = someParameters(arch, (_layer, to, from) => (to === 1 && from === 2 ? 0.6 : 0.1));
    const trace = aTrace(arch, parameters, 0.5);

    expect(edgeMath(trace, { layer: 0, from: 2, to: 1 })).toEqual({ input: 0.5, weight: 0.6, contribution: 0.3 });
    expect(edgeMath(trace, { layer: 5, from: 0, to: 0 })).toBeNull();
    const neuron = neuronMath(trace, { layer: 1, index: 1 });
    expect(neuron?.terms.map((t) => t.weight)).toEqual([0.1, 0.1, 0.6, 0.1]);
    expect(neuron?.bias).toBe(0.5);
    expect(neuron?.weightedSum).toBeCloseTo(0.5 * (0.1 + 0.1 + 0.6 + 0.1) + 0.5);
    expect(neuron?.activation).toBeCloseTo(Math.tanh(neuron?.weightedSum ?? Number.NaN));
    expect(neuronMath(trace, { layer: 1, index: 9 })).toBeNull();
  });

  // Red when the edges are ordered by signed value, so the large negative contribution is dropped.
  it('T10 topContributions(trace, 2) keeps the 2 largest abs(contribution) per target neuron', () => {
    const trace = aTrace(arch);
    const into0 = [0.1, -0.9, 0.5, 0.2];
    const edges = trace.edges.map((e) =>
      e.layer === 0 && e.to === 0 ? { ...e, contribution: into0[e.from] ?? 0 } : { ...e, contribution: 0 },
    );

    const kept = topContributions({ ...trace, edges }, 2).filter((e) => e.layer === 0 && e.to === 0);

    expect(kept.map((e) => e.from).sort()).toEqual([1, 2]);
    expect(topContributions({ ...trace, edges }, 2)).toHaveLength(6 + 6);
  });

  // Red when RELU returns the sum unchanged (a negative sum must give 0).
  it('T09b activate applies the layer function: LINEAR the sum, TANH tanh, RELU max(0, sum)', () => {
    expect(activate('LINEAR', -0.5)).toBe(-0.5);
    expect(activate('TANH', 0.5)).toBe(Math.tanh(0.5));
    expect(activate('RELU', -0.5)).toBe(0);
    expect(activate('RELU', 0.5)).toBe(0.5);
  });

  // Red when the compact number keeps testing for a comma (`text.includes(',')`): with a point the trailing zeros would stay.
  it('N03 mathLine with "," and ".": input 1.50 -> 1,5/1.5, 1.00 -> 1, weights (+0,70)/(+0.70), sum +0,20/+0.20; a zero bias is left out in both', () => {
    const terms = [
      { input: 1.5, weight: 0.7, contribution: 1.05 },
      { input: 1, weight: -0.5, contribution: -0.5 },
    ];

    expect(mathLine(terms, 0, 0.2, ',')).toBe('1,5 × (+0,70) + 1 × (−0,50) = +0,20');
    expect(mathLine(terms, 0, 0.2, '.')).toBe('1.5 × (+0.70) + 1 × (−0.50) = +0.20');
    expect(mathLine(terms, 0.1, 0.3, '.')).toBe('1.5 × (+0.70) + 1 × (−0.50) + (+0.10) = +0.30');
  });
});
