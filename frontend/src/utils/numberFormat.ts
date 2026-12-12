const MINUS = '−';
const DASH = '—';

/** Rounds to `digits` decimals as a non-negative magnitude; a result that is 0 carries no sign. */
function magnitude(value: number, digits: number): { text: string; zero: boolean } {
  const rounded = Math.abs(value).toFixed(digits);
  return { text: rounded.replace('.', ','), zero: Number(rounded) === 0 };
}

/**
 * Signed number with a decimal comma: `+0,70`, `−0,40` (U+2212), `0,00`; never `-0`.
 *
 * @param value - the number
 * @param digits - decimals after the comma
 */
export function formatSigned(value: number, digits: number): string {
  if (!Number.isFinite(value)) return DASH;
  const { text, zero } = magnitude(value, digits);
  if (zero) return text;
  return `${value < 0 ? MINUS : '+'}${text}`;
}

/**
 * Number with a decimal comma and a minus sign only when negative: `0,70`, `−0,40`, `0,00`.
 *
 * @param value - the number
 * @param digits - decimals after the comma
 */
export function formatPlain(value: number, digits: number): string {
  if (!Number.isFinite(value)) return DASH;
  const { text, zero } = magnitude(value, digits);
  return !zero && value < 0 ? `${MINUS}${text}` : text;
}
