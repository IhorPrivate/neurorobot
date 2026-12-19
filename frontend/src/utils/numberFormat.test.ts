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

  // Red when the `separator` argument is ignored: an English page would show a comma, or a Ukrainian call with '.' a comma.
  it('N01 formatSigned and formatPlain take the separator per call: (0.7, 2) +0,70/+0.70; (-0.4, 2) −0,40/−0.40; zero 0,00/0.00; (2.5, 1) plain 2,5/2.5; the default is the comma', () => {
    expect([',', '.'].map((separator) => formatSigned(0.7, 2, separator))).toEqual(['+0,70', '+0.70']);
    expect([',', '.'].map((separator) => formatSigned(-0.4, 2, separator))).toEqual(['−0,40', '−0.40']);
    expect([',', '.'].map((separator) => formatSigned(0, 2, separator))).toEqual(['0,00', '0.00']);
    expect([',', '.'].map((separator) => formatSigned(-0.004, 2, separator))).toEqual(['0,00', '0.00']);
    expect([',', '.'].map((separator) => formatPlain(2.5, 1, separator))).toEqual(['2,5', '2.5']);
    expect(formatSigned(0.7, 2)).toBe('+0,70');
    expect(formatPlain(2.5, 1)).toBe('2,5');
  });
});
