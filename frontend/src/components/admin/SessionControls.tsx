import type { ReactElement } from 'react';

import { PrimaryButton } from '@/components/layout/PrimaryButton';
import { ADMIN_TEXTS } from '@/constants/adminTexts';
import type { ControlsView } from '@/hooks/useSessionPanel';

import styles from './SessionControls.module.scss';

/** The teacher's commands of the live session, the pause message field and the result of the last command. */
export function SessionControls({ items, pauseMessage, result, pauseNotice }: ControlsView): ReactElement {
  return (
    <section className={styles.controls} aria-label={ADMIN_TEXTS.CONTROLS.GROUP}>
      {pauseMessage === null ? null : (
        <label className={styles.message}>
          <span>{ADMIN_TEXTS.CONTROLS.PAUSE_MESSAGE}</span>
          <input
            className={styles.input}
            type="text"
            maxLength={pauseMessage.max}
            value={pauseMessage.value}
            onChange={(event) => {
              pauseMessage.onChange(event.target.value);
            }}
          />
        </label>
      )}
      <div className={styles.buttons}>
        {items.map((item) => (
          <PrimaryButton key={item.id} variant={item.variant} disabledReason={item.disabledReason} onClick={item.onClick}>
            {item.label}
          </PrimaryButton>
        ))}
      </div>
      <p className={styles.notice} role="status" aria-live="polite">
        {pauseNotice}
      </p>
      <p className={styles.result} role="status" aria-live="polite">
        {result}
      </p>
    </section>
  );
}
