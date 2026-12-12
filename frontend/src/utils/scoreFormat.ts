import { UI_TEXTS } from '@/constants/uiTexts';

const MINUS = '−';

/**
 * Score for display: one decimal, comma separator.
 *
 * @param value - score, or null when there is none yet
 * @returns for example `72,5`; the dash text for null or a non-finite number
 */
export function formatScore(value: number | null): string {
  if (value === null || !Number.isFinite(value)) return UI_TEXTS.BOARD.NO_SCORE;
  return value.toFixed(1).replace('.', ',');
}

/**
 * Reward for display, always with its sign: `+1,25`, `−0,40`, `0,00`.
 *
 * @param value - reward
 * @returns two decimals, comma separator, U+2212 for a negative value
 */
export function formatReward(value: number): string {
  const text = Math.abs(value).toFixed(2).replace('.', ',');
  if (Number(text.replace(',', '.')) === 0) return '0,00';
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
