import { describe, expect, it, vi } from 'vitest';

import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';

import { architectureLabel } from './architectureView';

vi.mock(import('@/utils/language'), async (orig) => ({ ...(await orig()), LANGUAGE: 'en' as const, DECIMAL_SEPARATOR: '.' }));

describe('architectureView in English', () => {
  // Red when the Russian-style rule stays in `architectureView`: 21 would read `neuron` and 2 `neurons` by the wrong category.
  it('A01 architectureLabel([1]) uses neuron; [3] and [21] use neurons', () => {
    expect(architectureLabel([1])).toBe(T.ARCHITECT.ONE_HIDDEN('1 neuron'));
    expect(architectureLabel([3])).toBe(T.ARCHITECT.ONE_HIDDEN('3 neurons'));
    expect(architectureLabel([21])).toBe(T.ARCHITECT.ONE_HIDDEN('21 neurons'));
  });
});
