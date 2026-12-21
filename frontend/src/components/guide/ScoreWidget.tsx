import type { ReactElement } from 'react';

import { useScoreWidget } from '@/hooks/useScoreWidget';

import styles from './ScoreWidget.module.scss';

/** Two steppers (collisions, steps) and the quality, speed and total they give. */
export function ScoreWidget(): ReactElement {
  const vm = useScoreWidget();
  return (
    <div className={styles.widget} role="group" aria-label={vm.title} data-testid="guide-score">
      <div className={styles.steppers}>
        {vm.steppers.map((stepper) => (
          <div key={stepper.id} className={styles.stepper} data-stepper={stepper.id}>
            <span className={styles.stepperLabel}>{stepper.label}</span>
            <button
              type="button"
              className={styles.step}
              aria-label={stepper.lessLabel}
              disabled={!stepper.canLess}
              onClick={stepper.onLess}
            >
              −
            </button>
            <span className={styles.value} aria-live="polite">
              {stepper.valueText}
            </span>
            <button
              type="button"
              className={styles.step}
              aria-label={stepper.moreLabel}
              disabled={!stepper.canMore}
              onClick={stepper.onMore}
            >
              +
            </button>
          </div>
        ))}
      </div>
      <ul className={styles.bars}>
        {vm.bars.map((bar) => (
          <li key={bar.id} className={styles.row} data-bar={bar.id}>
            <span className={styles.barLabel}>{bar.label}</span>
            <span className={styles.track} aria-hidden="true">
              <span className={styles.fill} style={{ width: bar.width }} />
            </span>
            <span className={styles.number} data-testid={bar.testId}>
              {bar.valueText}
            </span>
          </li>
        ))}
      </ul>
      <p className={styles.formula}>{vm.formula}</p>
    </div>
  );
}
