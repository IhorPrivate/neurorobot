import type { ReactElement } from 'react';
import { Link } from 'react-router';

import { ScoreBadge } from '@/components/board/ScoreBadge';
import { SHELL_TEXTS } from '@/constants/playerTexts';
import { ROUTES } from '@/constants/routes';
import { UI_TEXTS } from '@/constants/uiTexts';
import { useFinalResult } from '@/hooks/useFinalResult';

import styles from './FinalView.module.scss';

const TEXTS = SHELL_TEXTS.FINAL;

/** The end of the session: personal scores, places, an honest line about learning and one next step. */
export function FinalView(): ReactElement {
  const vm = useFinalResult();
  if (vm.cancelled) {
    return (
      <section className={styles.final} aria-labelledby="final-heading">
        <h2 id="final-heading" className={styles.heading}>
          {TEXTS.CANCELLED}
        </h2>
        <p className={styles.text}>{TEXTS.CANCELLED_HINT}</p>
      </section>
    );
  }
  return (
    <section className={styles.final} aria-labelledby="final-heading">
      <h2 id="final-heading" className={styles.heading}>
        {TEXTS.HEADING}
      </h2>
      <ScoreBadge value={vm.overall} label={TEXTS.OVERALL} size="l" />
      <ul className={styles.stages}>
        {vm.stages.map((row) => (
          <li key={row.stageNo} className={styles.stage}>
            <h3 className={styles.sub}>{TEXTS.STAGE_SCORE(row.title)}</h3>
            <div className={styles.scores}>
              <ScoreBadge value={row.combined} label={UI_TEXTS.BOARD.OVERALL} />
              <ScoreBadge value={row.quality} label={UI_TEXTS.BOARD.QUALITY} />
              <ScoreBadge value={row.speed} label={UI_TEXTS.BOARD.SPEED} />
            </div>
          </li>
        ))}
      </ul>
      {vm.places.length === 0 ? null : (
        <dl className={styles.places}>
          {vm.places.map((place) => (
            <div key={place.label} className={styles.place}>
              <dt>{place.label}</dt>
              <dd>{place.text}</dd>
            </div>
          ))}
        </dl>
      )}
      {vm.learned === null ? null : (
        <div>
          <h3 className={styles.sub}>{TEXTS.LEARNED}</h3>
          <p className={styles.text}>{vm.learned}</p>
        </div>
      )}
      {vm.cta === null ? null : (
        <div className={styles.cta}>
          <h3 className={styles.sub}>{TEXTS.NEXT}</h3>
          <p className={styles.text}>{vm.cta.text}</p>
          <a className={styles.link} href={vm.cta.url} target="_blank" rel="noopener noreferrer">
            {vm.cta.title}
          </a>
        </div>
      )}
      <Link className={styles.link} to={ROUTES.PLAYER_HISTORY}>
        {TEXTS.HISTORY_LINK}
      </Link>
    </section>
  );
}
