import { useId, type ReactNode } from 'react';

import { UI_TEXTS } from '@/constants/uiTexts';

import styles from './PrimaryButton.module.scss';

/** Props of `PrimaryButton`. */
export interface PrimaryButtonProps {
  children: ReactNode;
  onClick?: () => void;
  /** Default `button`. */
  type?: 'button' | 'submit';
  /** Default `primary`. */
  variant?: 'primary' | 'secondary' | 'danger';
  /** Busy: `aria-busy`, no clicks. */
  pending?: boolean;
  /** When set, the button is disabled and the reason is shown as text under it. */
  disabledReason?: string | null;
}

/** Large touch button; a disabled one always says why. */
export function PrimaryButton({
  children,
  onClick,
  type = 'button',
  variant = 'primary',
  pending = false,
  disabledReason = null,
}: PrimaryButtonProps) {
  const reasonId = useId();
  const reason = disabledReason !== null && disabledReason !== '' ? disabledReason : null;
  return (
    <span className={styles.wrap}>
      <button
        type={type}
        className={styles.button}
        data-variant={variant}
        disabled={reason !== null || pending}
        aria-busy={pending}
        aria-describedby={reason === null ? undefined : reasonId}
        onClick={onClick}
      >
        {children}
        {pending ? <span className={styles.pending}>{UI_TEXTS.COMMON.PENDING}</span> : null}
      </button>
      {reason === null ? null : (
        <span id={reasonId} className={styles.reason}>
          {reason}
        </span>
      )}
    </span>
  );
}
