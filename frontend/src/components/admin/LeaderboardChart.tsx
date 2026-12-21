import type { ReactElement } from 'react';

import { UI_TEXTS } from '@/constants/uiTexts';
import { useLeaderboardChart } from '@/hooks/useLeaderboardChart';
import type { LeaderboardView } from '@/types';

import styles from './LeaderboardChart.module.scss';

/** Props of `LeaderboardChart`. */
export interface LeaderboardChartProps {
  board: LeaderboardView;
}

/** Horizontal bars of the overall score, one per place, on the 0 to 100 scale; the bars grow in. */
export function LeaderboardChart({ board }: LeaderboardChartProps): ReactElement {
  const view = useLeaderboardChart(board);
  return (
    <figure className={styles.chart} aria-label={view.title}>
      <figcaption className={styles.title}>{view.title}</figcaption>
      {view.bars.length === 0 ? (
        <p className={styles.empty}>{UI_TEXTS.BOARD.EMPTY}</p>
      ) : (
        <ol className={styles.bars}>
          {view.bars.map((bar) => (
            <li key={bar.key} className={styles.bar} data-place={bar.position}>
              <span className={styles.place}>{bar.position}</span>
              <span className={styles.alias}>{bar.alias}</span>
              <span className={styles.track}>
                <span className={styles.fill} style={{ width: `${String(bar.percent)}%` }} />
              </span>
              <span className={styles.score}>{bar.score}</span>
            </li>
          ))}
        </ol>
      )}
    </figure>
  );
}
