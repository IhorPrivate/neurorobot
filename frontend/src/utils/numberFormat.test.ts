import { describe, expect, it } from 'vitest';

import { formatPlain, formatSigned } from './numberFormat';

describe('numberFormat', () => {
  // Red when the minus sign is the ASCII hyphen or the plus is dropped.
  it('T01 formatSigned gives +0,70, −0,40 (U+2212), 0,00 and 0,0 for -0.04 at 1 digit', () => {
    expect(formatSigned(0.7, 2)).toBe('+0,70');
    expect(formatSigned(-0.4, 2)).toBe('−0,40');
    expect(formatSigned(0, 2)).toBe('0,00');
    expect(formatSigned(-0.04, 1)).toBe('0,0');
  });

  // Red when a non-finite value is formatted as a number instead of the dash.
  it('T01b formatSigned and formatPlain give a dash for a value that is not finite', () => {
    expect(formatSigned(Number.NaN, 2)).toBe('—');
    expect(formatPlain(Number.POSITIVE_INFINITY, 2)).toBe('—');
  });

  // Red when the plain format shows a plus sign, an ASCII hyphen or a negative zero.
  it('T01c formatPlain shows a minus only for a negative number: 0,70, −0,40, 0,00', () => {
    expect(formatPlain(0.7, 2)).toBe('0,70');
    expect(formatPlain(-0.4, 2)).toBe('−0,40');
    expect(formatPlain(-0.001, 2)).toBe('0,00');
  });
});
