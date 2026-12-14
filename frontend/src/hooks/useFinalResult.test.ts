import { describe, expect, it } from 'vitest';

import { SHELL_TEXTS } from '@/constants/playerTexts';

import { learnedLine } from './useFinalResult';

const summary = (first: number | null, last: number | null) => ({ meanReward: 0.1, successRate: 0.5, firstQuarterSuccessRate: first, lastQuarterSuccessRate: last, meanSteps: 9 });

describe('learnedLine', () => {
  // Red when a lower or equal rate is called an improvement: the line must stay honest.
  it('T100 an improved rate gives the "was X %, now Y %" text; an equal or lower rate and null rates give the flat text; no summary gives null', () => {
    expect(learnedLine(summary(0.2, 0.6))).toBe(SHELL_TEXTS.FINAL.LEARNED_UP(20, 60));
    expect(learnedLine(summary(0.5, 0.5))).toBe(SHELL_TEXTS.FINAL.LEARNED_FLAT);
    expect(learnedLine(summary(0.6, 0.2))).toBe(SHELL_TEXTS.FINAL.LEARNED_FLAT);
    expect(learnedLine(summary(null, 0.6))).toBe(SHELL_TEXTS.FINAL.LEARNED_FLAT);
    expect(learnedLine(summary(0.2, null))).toBe(SHELL_TEXTS.FINAL.LEARNED_FLAT);
    expect(learnedLine(null)).toBeNull();
  });
});
