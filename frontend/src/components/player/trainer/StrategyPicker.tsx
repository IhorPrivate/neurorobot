import type { ReactElement } from 'react';

import { TRAINER_TEXTS } from '@/constants/trainerTexts';
import type { TrainingStrategy } from '@/types';
import type { StrategyOptionView } from '@/utils/trainingView';

import styles from './StrategyPicker.module.scss';

/** Props of `StrategyPicker`. */
export interface StrategyPickerProps {
  strategies: StrategyOptionView[];
  onPick: (strategy: TrainingStrategy) => void;
}

/** The three strategies with the world's description of each; the locked ones say why. */
export function StrategyPicker({ strategies, onPick }: StrategyPickerProps): ReactElement {
  return (
    <fieldset className={styles.group}>
      <legend className={styles.legend}>{TRAINER_TEXTS.TRAINING.STRATEGIES}</legend>
      {strategies.map((s) => (
        <label key={s.strategy} className={styles.option} data-selected={s.selected}>
          <input
            type="radio"
            name="training-strategy"
            checked={s.selected}
            disabled={s.disabledReason !== null}
            onChange={() => {
              onPick(s.strategy);
            }}
          />
          <span className={styles.text}>
            <span className={styles.title}>{s.title}</span>
            <span className={styles.description}>{s.description}</span>
            {s.disabledReason !== null && <span className={styles.reason}>{s.disabledReason}</span>}
          </span>
        </label>
      ))}
    </fieldset>
  );
}
