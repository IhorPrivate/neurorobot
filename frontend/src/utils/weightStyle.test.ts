import { describe, expect, it } from 'vitest';

import { edgeLabel, edgeWidth, weightSign } from './weightStyle';

describe('weightStyle', () => {
  // Red when positive and negative are swapped, or the neutral band is dropped.
  it('T02 weightSign: 0.06 is positive, -0.06 negative, 0.04 and -0.04 neutral', () => {
    expect(weightSign(0.06)).toBe('positive');
    expect(weightSign(-0.06)).toBe('negative');
    expect(weightSign(0.04)).toBe('neutral');
    expect(weightSign(-0.04)).toBe('neutral');
  });

  // Red when the width uses the signed weight, so that w and -w differ.
  it('T03 edgeWidth grows with abs(w), is the same for w and -w and is clamped to 1..6', () => {
    expect(edgeWidth(0)).toBe(1);
    expect(edgeWidth(0.5)).toBeGreaterThan(edgeWidth(0.2));
    expect(edgeWidth(-0.5)).toBe(edgeWidth(0.5));
    expect(edgeWidth(1)).toBe(6);
    expect(edgeWidth(7)).toBe(6);
    expect(edgeWidth(-7)).toBe(6);
  });

  // Red when the label loses its sign.
  it('T03b edgeLabel is the signed weight with one decimal', () => {
    expect(edgeLabel(0.7)).toBe('+0,7');
    expect(edgeLabel(-0.4)).toBe('−0,4');
  });
});
