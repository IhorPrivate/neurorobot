import type { WeightSign } from '@/types/network';

import { formatSigned } from './numberFormat';

/**
 * Sign class of a weight; neutral when it shows as 0,0.
 *
 * @param weight - the weight
 */
export function weightSign(weight: number): WeightSign {
  if (Math.round(Math.abs(weight) * 10) === 0) return 'neutral';
  return weight > 0 ? 'positive' : 'negative';
}

/**
 * Stroke width of an edge: 1 for 0, 6 for |w| >= 1.
 *
 * @param weight - the weight
 */
export function edgeWidth(weight: number): number {
  return 1 + 5 * Math.min(1, Math.abs(weight));
}

/**
 * Text of a weight on the graph: sign and one decimal (`+0,7`).
 *
 * @param weight - the weight
 */
export function edgeLabel(weight: number): string {
  return formatSigned(weight, 1);
}
