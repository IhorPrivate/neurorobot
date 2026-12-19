import { DECIMAL_SEPARATOR } from '@/utils/language';

const MINUS = '−';
const DASH = '—';

/** Rounds to `digits` decimals as a non-negative magnitude; a result that is 0 carries no sign. */
function magnitude(value: number, digits: number, separator: string): { text: string; zero: boolean } {
  const rounded = Math.abs(value).toFixed(digits);
  return { text: rounded.replace('.', separator), zero: Number(rounded) === 0 };
}

/**
 * Signed number with the decimal separator of the language: `+0,70`, `−0,40` (U+2212), `0,00`; never `-0`.
 *
 * @param value - the number
 * @param digits - decimals after the separator
 * @param separator - decimal separator, default that of the interface language
 */
export function formatSigned(value: number, digits: number, separator: string = DECIMAL_SEPARATOR): string {
  if (!Number.isFinite(value)) return DASH;
  const { text, zero } = magnitude(value, digits, separator);
  if (zero) return text;
  return `${value < 0 ? MINUS : '+'}${text}`;
}

/**
 * Number with the decimal separator of the language and a minus sign only when negative: `0,70`, `−0,40`, `0,00`.
 *
 * @param value - the number
 * @param digits - decimals after the separator
 * @param separator - decimal separator, default that of the interface language
 */
export function formatPlain(value: number, digits: number, separator: string = DECIMAL_SEPARATOR): string {
  if (!Number.isFinite(value)) return DASH;
  const { text, zero } = magnitude(value, digits, separator);
  return !zero && value < 0 ? `${MINUS}${text}` : text;
}
