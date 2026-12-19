import { UI_TEXTS } from '@/constants/uiTexts';
import { DECIMAL_SEPARATOR } from '@/utils/language';

const MINUS = '−';

/**
 * Score for display: one decimal, decimal separator of the language.
 *
 * @param value - score, or null when there is none yet
 * @param separator - decimal separator, default that of the interface language
 * @returns for example `72,5`; the dash text for null or a non-finite number
 */
export function formatScore(value: number | null, separator: string = DECIMAL_SEPARATOR): string {
  if (value === null || !Number.isFinite(value)) return UI_TEXTS.BOARD.NO_SCORE;
  return value.toFixed(1).replace('.', separator);
}

/**
 * Reward for display, always with its sign: `+1,25`, `−0,40`, `0,00`.
 *
 * @param value - reward
 * @param separator - decimal separator, default that of the interface language
 * @returns two decimals, the separator, U+2212 for a negative value
 */
export function formatReward(value: number, separator: string = DECIMAL_SEPARATOR): string {
  const fixed = Math.abs(value).toFixed(2);
  const text = fixed.replace('.', separator);
  if (Number(fixed) === 0) return text;
  return `${value < 0 ? MINUS : '+'}${text}`;
}

/**
 * Share for display as a percent.
 *
 * @param rate - value from 0 to 1
 * @returns for example `75 %`
 */
export function formatPercent(rate: number): string {
  return `${String(Math.round(rate * 100))} %`;
}
