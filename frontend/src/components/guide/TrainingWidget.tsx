import type { ReactElement } from 'react';

import { useTrainingWidget } from '@/hooks/useTrainingWidget';

import styles from './TrainingWidget.module.scss';

/** A pretend training run: each press adds a pack of episodes and a point to the success curve. */
export function TrainingWidget(): ReactElement {
  const vm = useTrainingWidget();
  return (
    <div className={styles.widget} role="group" aria-label={vm.title} data-testid="guide-training">
      <svg className={styles.chart} viewBox="0 0 240 120" role="img" aria-label={vm.chartLabel}>
        <line className={styles.axis} x1="12" y1={vm.baseY} x2="236" y2={vm.baseY} />
        <line className={styles.guide} x1="12" y1={vm.midY} x2="236" y2={vm.midY} />
        <text className={styles.tick} x="236" y={vm.midY - 4} textAnchor="end">
          {vm.midLabel}
        </text>
        {vm.slots.map((x) => (
          <circle key={x} className={styles.slot} cx={x} cy={vm.baseY} r="5" />
        ))}
        <polyline key={vm.packs} className={styles.curve} points={vm.points} pathLength={1} />
        {vm.dots.map((dot) => (
          <circle
            key={dot.pack}
            className={styles.dot}
            data-last={dot.last}
            cx={dot.x}
            cy={dot.y}
            r={dot.last ? 7 : 5}
          />
        ))}
      </svg>
      <div className={styles.figures}>
        <p className={styles.figure} data-testid="guide-training-episodes">
          {vm.episodesText}
        </p>
        <p className={styles.figure} data-testid="guide-training-success" aria-live="polite">
          {vm.successText}
        </p>
      </div>
      <div className={styles.buttons}>
        <button type="button" className={styles.train} disabled={!vm.canTrain} onClick={vm.onTrain}>
          {vm.trainLabel}
        </button>
        <button type="button" className={styles.reset} disabled={!vm.canReset} onClick={vm.onReset}>
          {vm.resetLabel}
        </button>
      </div>
      <p className={styles.note}>{vm.note}</p>
    </div>
  );
}
