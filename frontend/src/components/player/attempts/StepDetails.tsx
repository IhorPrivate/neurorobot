import type { ReactElement } from 'react';

import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import type { StepView } from '@/utils/attemptView';

import styles from './StepDetails.module.scss';

/** Props of `StepDetails`. */
export interface StepDetailsProps {
  /** The step shown; null for the initial state. */
  step: StepView | null;
}

/** One replay step: the action, what happened and the Q of every action. */
export function StepDetails({ step }: StepDetailsProps): ReactElement {
  if (step === null) return <p className={styles.note}>{T.REPLAY.START}</p>;
  return (
    <section className={styles.step} aria-label={step.title}>
      <h3 className={styles.title}>{step.title}</h3>
      <p className={styles.action}>{T.REPLAY.ACTION(step.action)}</p>
      <h4 className={styles.subtitle}>{T.REPLAY.EVENTS}</h4>
      {step.events.length === 0 ? (
        <p className={styles.note}>{T.REPLAY.NO_EVENTS}</p>
      ) : (
        <ul className={styles.events}>
          {step.events.map((event, index) => (
            // A step can hold two equal events; the list never reorders (R1-19).
            <li key={`${String(index)}-${event}`}>{event}</li>
          ))}
        </ul>
      )}
      {step.mistakes === null ? null : <p className={styles.mistakes}>{step.mistakes}</p>}
      <h4 className={styles.subtitle}>{T.REPLAY.SCORES}</h4>
      <ul className={styles.scores}>
        {step.scores.map((score) => (
          <li key={score.key} className={styles.score} data-chosen={score.chosen ? 'true' : undefined}>
            <span>{score.title}</span>
            <span className={styles.value}>
              {score.value}
              {score.chosen ? ` (${T.REPLAY.CHOSEN})` : ''}
            </span>
          </li>
        ))}
      </ul>
      <p className={styles.note}>{T.REPLAY.SCORES_NOTE}</p>
    </section>
  );
}
