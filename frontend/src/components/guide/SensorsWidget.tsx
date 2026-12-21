import type { ReactElement } from 'react';

import { useSensorsWidget } from '@/hooks/useSensorsWidget';
import type { GuideSensorKey } from '@/types/guide';

import styles from './SensorsWidget.module.scss';

/** Small pictogram of a sensor: a brick wall, or a flag with an arrow to its side. */
function SensorIcon({ sensor }: { sensor: GuideSensorKey }): ReactElement {
  return (
    <svg className={styles.icon} viewBox="0 0 24 24" aria-hidden="true" data-sensor={sensor}>
      {sensor === 'wall_ahead' ? (
        <g className={styles.wall}>
          <rect className={styles.brick} x="2" y="4" width="20" height="16" rx="2" />
          <path d="M2 12h20M8 4v8M16 12v8" />
        </g>
      ) : (
        <g className={styles.flag} transform={sensor === 'goal_left' ? 'matrix(-1 0 0 1 24 0)' : undefined}>
          <path d="M14 3v18" />
          <path className={styles.cloth} d="M14 3l8 4-8 4z" />
          <path d="M11 15H2m0 0l3-3m-3 3l3 3" />
        </g>
      )}
    </svg>
  );
}

/** Three sensor toggles and the score of every action: the robot picks the highest one. */
export function SensorsWidget({ showWeights = false }: { showWeights?: boolean }): ReactElement {
  const vm = useSensorsWidget();
  return (
    <div className={styles.widget} role="group" aria-label={vm.title} data-testid="guide-sensors" data-weights={showWeights}>
      <div className={styles.toggles}>
        {vm.sensors.map((sensor) => (
          <button
            key={sensor.key}
            type="button"
            className={styles.toggle}
            aria-pressed={sensor.on}
            data-sensor={sensor.key}
            onClick={sensor.onToggle}
          >
            <SensorIcon sensor={sensor.key} />
            <span className={styles.toggleLabel}>{sensor.label}</span>
          </button>
        ))}
      </div>
      <div className={styles.head} aria-hidden="true">
        <span>{showWeights ? vm.weightLabel : ''}</span>
        <span>{vm.scoreLabel}</span>
      </div>
      <ul className={styles.actions}>
        {vm.actions.map((action) => (
          <li key={action.key} className={styles.action} data-chosen={action.chosen} data-action={action.key}>
            <span className={styles.actionLabel}>
              {action.label}
              {action.chosen && <span aria-hidden="true"> ★</span>}
            </span>
            {showWeights ? (
              <span className={styles.weights}>
                {action.weights.map((weight) => (
                  <span key={weight.sensor} className={styles.weight} data-sign={weight.sign} data-active={weight.active}>
                    <SensorIcon sensor={weight.sensor} />
                    {weight.text}
                  </span>
                ))}
              </span>
            ) : (
              <span className={styles.bar} aria-hidden="true">
                <span className={styles.barFill} data-sign={action.sign} style={{ width: action.barWidth }} />
              </span>
            )}
            <span className={styles.score} data-sign={action.sign}>
              {action.scoreText}
            </span>
          </li>
        ))}
      </ul>
      <p className={styles.result} role="status" data-testid="guide-sensors-result">
        {vm.resultText}
      </p>
    </div>
  );
}
