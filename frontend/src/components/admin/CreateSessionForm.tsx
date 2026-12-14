import type { ReactElement } from 'react';

import { PrimaryButton } from '@/components/layout/PrimaryButton';
import { ADMIN_TEXTS } from '@/constants/adminTexts';
import type { CreateFormView } from '@/hooks/useSessionPanel';

import styles from './CreateSessionForm.module.scss';

/** Form that creates a session: the world to play (title, description, level names) and the fixed lesson length. */
export function CreateSessionForm({
  options,
  selectedId,
  onSelect,
  onSubmit,
  pending,
  disabledReason,
  error,
}: CreateFormView): ReactElement {
  return (
    <form
      className={styles.form}
      onSubmit={(event) => {
        event.preventDefault();
        onSubmit();
      }}
    >
      <h2 className={styles.title}>{ADMIN_TEXTS.PANEL.NEW_SESSION}</h2>
      <fieldset className={styles.worlds}>
        <legend>{ADMIN_TEXTS.PANEL.WORLD}</legend>
        {options.map((option) => (
          <label key={option.id} className={styles.world}>
            <input
              type="radio"
              name="world"
              value={option.id}
              checked={option.id === selectedId}
              onChange={() => {
                onSelect(option.id);
              }}
            />
            <span className={styles.worldText}>
              <strong>{option.title}</strong>
              <span>{option.description}</span>
              <span className={styles.levels}>{option.levels}</span>
            </span>
          </label>
        ))}
      </fieldset>
      <p className={styles.duration}>{ADMIN_TEXTS.PANEL.DURATION}</p>
      <p className={styles.error} role="status" aria-live="polite">
        {error}
      </p>
      <PrimaryButton type="submit" pending={pending} disabledReason={disabledReason}>
        {ADMIN_TEXTS.PANEL.CREATE}
      </PrimaryButton>
    </form>
  );
}
