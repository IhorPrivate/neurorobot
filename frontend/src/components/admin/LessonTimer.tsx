import type { ReactElement } from 'react';

import { ADMIN_TEXTS } from '@/constants/adminTexts';
import type { TimerView } from '@/hooks/useSessionPanel';

import styles from './LessonTimer.module.scss';

/** Elapsed and (within the planned levels) remaining lesson time, the current phase, and the warning or over-time notice as text. */
export function LessonTimer({ elapsed, remaining, overtime, warning, phase }: TimerView): ReactElement {
  const T = ADMIN_TEXTS.TIMER;
  return (
    <section className={styles.timer} aria-label={T.GROUP}>
      <p className={styles.value}>
        <span className={styles.label}>{T.ELAPSED}</span> {elapsed}
      </p>
      {remaining === null ? null : (
        <p className={styles.value} data-state={overtime ? 'over' : warning ? 'warning' : 'normal'}>
          <span className={styles.label}>{T.REMAINING}</span> {overtime ? T.OVER : remaining}
        </p>
      )}
      {phase === null ? null : (
        <p className={styles.phase}>
          <span className={styles.label}>{T.PHASE}</span> {phase}
        </p>
      )}
      <p className={styles.notice} role="status" aria-live="polite">
        {warning ? T.WARNING : null}
      </p>
    </section>
  );
}
