import { describe, expect, it } from 'vitest';

import { anArchitecture, someParameters } from '@/test/uiKitBuilders';

import {
  applyDraft,
  buildPatch,
  clampWeight,
  isSameTarget,
  isValidTarget,
  parameterKey,
  parseParameterKey,
  savedValue,
  setDraftValue,
} from './weightDraft';

const ARCH = anArchitecture([4, 3, 3]);
// weight(layer, to, from) = 10 * layer + to + from / 10, bias = 0.5: every cell is distinguishable.
const PARAMS = someParameters(ARCH, (layer, to, from) => Math.round((layer + to / 10 + from / 100) * 1000) / 1000, 0.5);
const WEIGHT = { kind: 'weight', edge: { layer: 0, from: 2, to: 1 } } as const;
const BIAS = { kind: 'bias', neuron: { layer: 2, index: 1 } } as const;

describe('weightDraft', () => {
  // Red when the bias layer is sent without `- 1`, coordinates swap, savedValue reads the wrong cell or the draft keeps equal values.
  it('T64 weightDraft: keys of a weight and a bias; toPatch { layer, to, from, value }, bias layer = neuron.layer - 1; savedValue reads values[to * cols + from]', () => {
    expect(parameterKey(WEIGHT)).toBe('w:0:2:1');
    expect(parameterKey(BIAS)).toBe('b:2:1');
    expect(parseParameterKey('w:0:2:1')).toEqual(WEIGHT);
    expect(parseParameterKey('b:2:1')).toEqual(BIAS);
    expect(parseParameterKey('w:0:2')).toBeNull();
    expect(parseParameterKey('b:2:1:1')).toBeNull();
    expect(parseParameterKey('w:0:x:1')).toBeNull();
    expect(parseParameterKey('b:x:1')).toBeNull();
    expect(parseParameterKey('q:1:1')).toBeNull();
    expect(isSameTarget(WEIGHT, { kind: 'weight', edge: { layer: 0, from: 2, to: 1 } })).toBe(true);
    expect(isSameTarget(WEIGHT, BIAS)).toBe(false);
    expect(isSameTarget(null, WEIGHT)).toBe(false);

    const draft = new Map<string, number>([
      [parameterKey(WEIGHT), 0.25],
      [parameterKey(BIAS), -0.5],
    ]);

    expect(buildPatch(draft)).toEqual({
      changes: [{ layer: 0, to: 1, from: 2, value: 0.25 }],
      biasChanges: [{ layer: 1, index: 1, value: -0.5 }],
    });
    expect(buildPatch(new Map([['junk', 1]]))).toEqual({ changes: [], biasChanges: [] });

    const tensor = PARAMS.weights[0];
    expect(tensor?.cols).toBe(4);
    expect(savedValue(PARAMS, WEIGHT)).toBe(tensor?.values[1 * 4 + 2]);
    expect(savedValue(PARAMS, WEIGHT)).toBeCloseTo(0.12, 6);
    expect(savedValue(PARAMS, BIAS)).toBe(0.5);
    expect(savedValue(PARAMS, { kind: 'weight', edge: { layer: 0, from: 4, to: 0 } })).toBeNull();
    expect(savedValue(PARAMS, { kind: 'weight', edge: { layer: 5, from: 0, to: 0 } })).toBeNull();
    expect(savedValue(PARAMS, { kind: 'weight', edge: { layer: 0, from: -1, to: 0 } })).toBeNull();
    expect(savedValue(PARAMS, { kind: 'bias', neuron: { layer: 0, index: 0 } })).toBeNull();
    expect(savedValue(PARAMS, { kind: 'bias', neuron: { layer: 2, index: 9 } })).toBeNull();
    expect(isValidTarget(PARAMS, WEIGHT)).toBe(true);
    expect(isValidTarget(PARAMS, { kind: 'bias', neuron: { layer: 9, index: 0 } })).toBe(false);

    const saved = savedValue(PARAMS, WEIGHT) ?? 0;
    const changed = setDraftValue(new Map(), PARAMS, WEIGHT, 0.9);
    expect(changed.get('w:0:2:1')).toBe(0.9);
    expect(setDraftValue(changed, PARAMS, WEIGHT, saved).size).toBe(0);
    expect(setDraftValue(new Map(), PARAMS, WEIGHT, 7).get('w:0:2:1')).toBe(1);
    expect(setDraftValue(new Map(), PARAMS, WEIGHT, -7).get('w:0:2:1')).toBe(-1);
    expect(setDraftValue(new Map(), PARAMS, { kind: 'weight', edge: { layer: 9, from: 0, to: 0 } }, 0.3).size).toBe(0);
    expect(clampWeight(Number.NaN)).toBe(0);
    expect(clampWeight(0.1234567891)).toBe(0.123457);

    const lay = new Map<string, number>([
      [parameterKey(WEIGHT), 0.9],
      [parameterKey(BIAS), -0.2],
    ]);
    const applied = applyDraft(PARAMS, lay);

    expect(applied.weights[0]?.values[1 * 4 + 2]).toBe(0.9);
    expect(applied.biases[1]?.[1]).toBe(-0.2);
    expect(PARAMS.weights[0]?.values[1 * 4 + 2]).toBeCloseTo(0.12, 6);
    expect(PARAMS.biases[1]?.[1]).toBe(0.5);
    expect(applyDraft(PARAMS, new Map())).toBe(PARAMS);
    const outside = applyDraft(PARAMS, new Map([['w:9:0:0', 1], ['b:9:0', 1], ['junk', 1]]));
    expect(outside.weights).toEqual(PARAMS.weights);
    expect(outside.biases).toEqual(PARAMS.biases);
  });
});
