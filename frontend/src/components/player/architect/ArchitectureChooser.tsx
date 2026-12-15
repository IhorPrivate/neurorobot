import type { ReactElement } from 'react';

import { PrimaryButton } from '@/components/layout/PrimaryButton';
import { CommandMessage } from '@/components/player/shell/CommandMessage';
import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import type { ArchitectureChooserView } from '@/hooks/useArchitectPanel';

import styles from './ArchitectureChooser.module.scss';

/** Props of `ArchitectureChooser`. */
export interface ArchitectureChooserProps {
  view: ArchitectureChooserView;
}

/** Radio choice among the architectures the level allows, and the button that builds the network. */
export function ArchitectureChooser({ view }: ArchitectureChooserProps): ReactElement {
  return (
    <div className={styles.chooser}>
      <fieldset className={styles.fieldset} disabled={view.disabled || view.pending}>
        <legend className={styles.legend}>{T.ARCHITECT.CHOOSE}</legend>
        {view.choices.map((choice) => (
          <label key={choice.key} className={styles.option}>
            <input
              className={styles.radio}
              type="radio"
              name="architecture"
              value={choice.key}
              checked={choice.checked}
              onChange={() => {
                view.onPick(choice.key);
              }}
            />
            <span>
              {choice.label}
              {choice.current ? ` (${T.ARCHITECT.CURRENT})` : ''}
            </span>
          </label>
        ))}
      </fieldset>
      <p className={styles.note}>{T.ARCHITECT.NOTE}</p>
      <PrimaryButton onClick={view.onApply} pending={view.pending} disabledReason={view.disabledReason}>
        {T.ARCHITECT.APPLY}
      </PrimaryButton>
      <CommandMessage message={view.message} />
    </div>
  );
}
