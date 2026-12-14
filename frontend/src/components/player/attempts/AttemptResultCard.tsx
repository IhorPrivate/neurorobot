import type { ReactElement } from 'react';

import { ScoreBadge } from '@/components/board/ScoreBadge';
import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import type { AttemptResultView } from '@/utils/attemptView';

import styles from './AttemptResultCard.module.scss';

/** Props of `AttemptResultCard`. */
export interface AttemptResultCardProps {
  view: AttemptResultView;
}

/** Result of one attempt: quality, speed, points, mistakes by kind, coins, and why the run ended. */
export function AttemptResultCard({ view }: AttemptResultCardProps): ReactElement {
  return (
    <section className={styles.card} aria-label={view.title} data-outcome={view.outcome}>
      <h3 className={styles.title}>{view.title}</h3>
      <p className={styles.headline}>{view.headline}</p>
      {view.reason === null ? null : <p className={styles.reason}>{view.reason}</p>}
      <div className={styles.scores}>
        {view.showParts ? <ScoreBadge value={view.quality} label={T.RESULT.QUALITY} /> : null}
        {view.showParts ? <ScoreBadge value={view.speed} label={T.RESULT.SPEED} /> : null}
        <ScoreBadge value={view.combined} label={T.RESULT.SCORE} size="l" />
      </div>
      {view.isBest ? <p className={styles.best}>{T.RESULT.NEW_BEST}</p> : null}
      <h4 className={styles.subtitle}>{T.RESULT.MISTAKES}</h4>
      <ul className={styles.mistakes}>
        {view.mistakes.map((row) => (
          <li key={row.key}>
            {row.label}: {row.count}
          </li>
        ))}
      </ul>
      <p className={styles.meta}>{T.RESULT.BONUSES(view.bonuses)}</p>
      <p className={styles.meta}>{T.RESULT.COINS(view.coins)}</p>
    </section>
  );
}
