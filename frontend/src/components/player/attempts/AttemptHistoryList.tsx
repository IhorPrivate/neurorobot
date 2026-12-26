import type { ReactElement } from 'react';
import { Link } from 'react-router';

import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import { useAttemptHistoryView } from '@/hooks/useAttemptHistory';

import styles from './AttemptHistoryList.module.scss';

/** Own scored attempts of one stage, or of all; each links to its replay. */
export function AttemptHistoryList({ stage }: { stage?: number }): ReactElement {
  const view = useAttemptHistoryView(stage);
  return (
    <section className={styles.list} aria-labelledby="attempt-history-title">
      <h2 id="attempt-history-title" className={styles.title}>
        {T.HISTORY.TITLE}
      </h2>
      {view.loading ? <p className={styles.note}>{T.HISTORY.LOADING}</p> : null}
      {!view.loading && view.rows.length === 0 ? <p className={styles.note}>{T.HISTORY.EMPTY}</p> : null}
      <ul className={styles.rows}>
        {view.rows.map((row) => (
          <li key={row.id} className={styles.row} data-best={row.best ? 'true' : undefined}>
            <div className={styles.info}>
              <span className={styles.name}>
                {row.stageTitle === null ? row.title : `${row.stageTitle}: ${row.title}`}
              </span>
              <span className={styles.status}>{row.statusText}</span>
            </div>
            <span className={styles.score}>{row.score}</span>
            {row.best ? <span className={styles.best}>{T.HISTORY.BEST}</span> : null}
            {row.replayPath === null ? null : (
              <Link className={styles.link} to={row.replayPath} aria-label={T.HISTORY.OPEN_LABEL(row.title)}>
                {T.HISTORY.OPEN}
              </Link>
            )}
          </li>
        ))}
      </ul>
    </section>
  );
}
