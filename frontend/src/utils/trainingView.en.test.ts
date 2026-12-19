import { describe, expect, it, vi } from 'vitest';

import { buildSummaryRows } from './trainingView';

vi.mock(import('@/utils/language'), async (orig) => ({ ...(await orig()), LANGUAGE: 'en' as const, DECIMAL_SEPARATOR: '.' }));

describe('trainingView in English', () => {
  // Red when the mean steps keep the hand-made `.toFixed(1).replace('.', ',')`: an English page would read `12,3`.
  it('N05 the mean steps 12.34 read 12.3', () => {
    const rows = buildSummaryRows({ meanReward: 1, successRate: 0, firstQuarterSuccessRate: 0.2, lastQuarterSuccessRate: 0.6, meanSteps: 12.34 });

    expect(rows.map((r) => r.value)).toEqual(['20 %', '60 %', '0 %', '12.3']);
  });
});
