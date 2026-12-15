import { describe, expect, it, vi } from 'vitest';

import { formatScore, formatReward } from './scoreFormat';
import { mathLine } from './contribution';
import { DECIMAL_SEPARATORS } from '@/utils/language';
import { formatSigned } from './numberFormat';

vi.mock(import('@/utils/language'), async (orig) => ({ ...(await orig()), LANGUAGE: 'en' as const, DECIMAL_SEPARATOR: '.' }));

describe('numbers in English', () => {
  // Red when `DECIMAL_SEPARATOR` stays a comma: an English page would show `72,5`.
  it('N04 the defaults give a point: formatSigned(0.7, 2) +0.70, formatScore(72.5) 72.5, formatReward(0) 0.00, mathLine ends = +0.20; DECIMAL_SEPARATORS is { uk: ",", en: "." }', () => {
    expect(formatSigned(0.7, 2)).toBe('+0.70');
    expect(formatScore(72.5)).toBe('72.5');
    expect(formatReward(0)).toBe('0.00');
    expect(mathLine([{ input: 1, weight: 0.7, contribution: 0.7 }, { input: 1, weight: -0.5, contribution: -0.5 }], 0, 0.2)).toBe('1 × (+0.70) + 1 × (−0.50) = +0.20');
    expect(DECIMAL_SEPARATORS).toEqual({ uk: ',', en: '.' });
  });
});
