import { describe, expect, it } from 'vitest';

import { UI_TEXTS } from '@/constants/uiTexts';

import { formatPercent, formatReward, formatScore } from './scoreFormat';

describe('scoreFormat', () => {
  // Red when the decimal separator is a dot, or null is shown as a number.
  it('T22a formatScore(87.25) is 87,3 and null is the dash text', () => {
    expect(formatScore(87.25)).toBe('87,3');
    expect(formatScore(null)).toBe(UI_TEXTS.BOARD.NO_SCORE);
    expect(formatScore(Number.NaN)).toBe(UI_TEXTS.BOARD.NO_SCORE);
  });

  // Red when the sign or the U+2212 minus of a reward is lost.
  it('T22c formatReward always carries its sign and formatPercent rounds to whole percent', () => {
    expect(formatReward(1.25)).toBe('+1,25');
    expect(formatReward(-0.4)).toBe('−0,40');
    expect(formatReward(0)).toBe('0,00');
    expect(formatReward(-0.001)).toBe('0,00');
    expect(formatPercent(0.754)).toBe('75 %');
  });
});
