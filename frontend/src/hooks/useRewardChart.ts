import { UI_TEXTS } from '@/constants/uiTexts';
import { type ChartSize, scalePoints } from '@/utils/chartScale';
import { formatPercent, formatReward } from '@/utils/scoreFormat';

/** Default chart size in SVG units. */
export const DEFAULT_CHART_SIZE: ChartSize = { width: 320, height: 180 };

/** Input of `useRewardChart`. */
export interface UseRewardChartInput {
  points: ReadonlyArray<{ toEpisode: number; meanReward: number; successRate: number }>;
  size: ChartSize;
}

/** View model of `RewardChart`. */
export interface RewardChartView {
  empty: boolean;
  width: number;
  height: number;
  /** Polyline points of the mean reward (own scale). */
  rewardLine: string;
  /** Polyline points of the success rate (scale 0 to 1). */
  successLine: string;
  /** Latest values with sign and number, for the legend; empty strings when there are no points. */
  lastReward: string;
  lastSuccess: string;
  lastEpisode: string;
}

/**
 * Scales the training curve to two polylines and formats its latest values.
 *
 * @param input - curve points and chart size
 * @returns the view model; `empty` when there is nothing to draw
 */
export function useRewardChart(input: UseRewardChartInput): RewardChartView {
  const { points, size } = input;
  const last = points[points.length - 1];
  return {
    empty: last === undefined,
    width: size.width,
    height: size.height,
    rewardLine: scalePoints(points, size, (p) => p.meanReward),
    successLine: scalePoints(points, size, (p) => p.successRate, { min: 0, max: 1 }),
    lastReward: last === undefined ? '' : formatReward(last.meanReward),
    lastSuccess: last === undefined ? '' : formatPercent(last.successRate),
    lastEpisode: last === undefined ? '' : `${UI_TEXTS.CHART.EPISODE} ${String(last.toEpisode)}`,
  };
}
