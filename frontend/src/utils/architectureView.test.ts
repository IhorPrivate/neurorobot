import { describe, expect, it } from 'vitest';

import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import { anArchitecture } from '@/test/uiKitBuilders';

import { architectureChoices, architectureKey, architectureLabel, hiddenSizesOf } from './architectureView';

const OPTIONS = [{ hiddenLayerSizes: [] }, { hiddenLayerSizes: [2] }, { hiddenLayerSizes: [3] }];

describe('architectureView', () => {
  // Red when sizes are compared by array reference, a label is built wrong, or input/output layers count as hidden.
  it('T49 architectureView: labels of [], [2], [3]; sameArchitecture compares by value', () => {
    expect(architectureLabel([])).toBe(T.ARCHITECT.DIRECT);
    expect(architectureLabel([2])).toBe(T.ARCHITECT.ONE_HIDDEN(`2 ${T.ARCHITECT.NEURON_FEW}`));
    expect(architectureLabel([3])).toBe(T.ARCHITECT.ONE_HIDDEN(`3 ${T.ARCHITECT.NEURON_FEW}`));

    // The "sameArchitecture" rule: a fresh array with the same sizes is the same choice (by value, not by reference).
    expect(architectureKey([2])).toBe(architectureKey([1 + 1]));
    expect(architectureKey([2])).not.toBe(architectureKey([3]));
    expect(architectureKey([])).toBe('direct');
    const marked = architectureChoices(OPTIONS, [2, 0].slice(0, 1));
    expect(marked.map((choice) => choice.current)).toEqual([false, true, false]);
    expect(marked.map((choice) => choice.label)).toEqual([architectureLabel([]), architectureLabel([2]), architectureLabel([3])]);
    expect(architectureChoices(OPTIONS, []).map((choice) => choice.current)).toEqual([true, false, false]);

    // Plural of the neuron count and several hidden layers (11-14 take the many-form, 1 the one-form).
    expect(architectureLabel([1])).toBe(T.ARCHITECT.ONE_HIDDEN(`1 ${T.ARCHITECT.NEURON_ONE}`));
    expect(architectureLabel([5])).toBe(T.ARCHITECT.ONE_HIDDEN(`5 ${T.ARCHITECT.NEURON_MANY}`));
    expect(architectureLabel([12])).toBe(T.ARCHITECT.ONE_HIDDEN(`12 ${T.ARCHITECT.NEURON_MANY}`));
    expect(architectureLabel([3, 2])).toBe(T.ARCHITECT.MANY_HIDDEN(`3 + 2 ${T.ARCHITECT.NEURON_MANY}`));
    expect(architectureKey([3, 2])).toBe('3-2');

    // hiddenSizesOf reads only the dense layers.
    expect(hiddenSizesOf(anArchitecture([4, 3, 3]))).toEqual([3]);
    expect(hiddenSizesOf(anArchitecture([4, 3]))).toEqual([]);
  });
});
