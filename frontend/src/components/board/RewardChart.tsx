import { UI_TEXTS } from '@/constants/uiTexts';
import { DEFAULT_CHART_SIZE, useRewardChart } from '@/hooks/useRewardChart';

import styles from './RewardChart.module.scss';

/** One point of the training curve (`LiveTraining.curve` item). */
export interface RewardPoint {
  toEpisode: number;
  meanReward: number;
  successRate: number;
}

/** Props of `RewardChart`. */
export interface RewardChartProps {
  points: readonly RewardPoint[];
  /** Accessible name of the chart. */
  title: string;
  /** Size in SVG units; default 320 x 180. */
  size?: { width: number; height: number };
}

/** Line chart of mean reward (solid) and success rate (dashed) over episodes, with a text legend. */
export function RewardChart({ points, title, size = DEFAULT_CHART_SIZE }: RewardChartProps) {
  const view = useRewardChart({ points, size });
  if (view.empty) return <p className={styles.empty}>{UI_TEXTS.CHART.NO_DATA}</p>;
  return (
    <figure className={styles.chart}>
      <svg className={styles.svg} viewBox={`0 0 ${String(view.width)} ${String(view.height)}`} role="img" aria-label={title}>
        <title>{title}</title>
        <rect className={styles.frame} width={view.width} height={view.height} rx="6" />
        <polyline className={styles.reward} points={view.rewardLine} />
        <polyline className={styles.success} points={view.successLine} />
      </svg>
      <figcaption className={styles.legend}>
        <span className={styles.item} data-series="reward">
          {UI_TEXTS.CHART.MEAN_REWARD}: {view.lastReward}
        </span>
        <span className={styles.item} data-series="success">
          {UI_TEXTS.CHART.SUCCESS_RATE}: {view.lastSuccess}
        </span>
        <span className={styles.item}>{view.lastEpisode}</span>
      </figcaption>
    </figure>
  );
}
