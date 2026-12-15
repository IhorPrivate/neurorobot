import type { ReactElement } from 'react';

import { PrimaryButton } from '@/components/layout/PrimaryButton';
import { SHELL_TEXTS } from '@/constants/playerTexts';

import styles from './RecoveryCodeNotice.module.scss';

/** Props of `RecoveryCodeNotice`. */
export interface RecoveryCodeNoticeProps {
  recoveryCode: string;
  onStart: () => void;
}

/** The personal recovery code, shown once after joining. */
export function RecoveryCodeNotice({ recoveryCode, onStart }: RecoveryCodeNoticeProps): ReactElement {
  return (
    <section className={styles.notice} aria-labelledby="recovery-heading">
      <h2 id="recovery-heading" className={styles.heading}>
        {SHELL_TEXTS.RECOVERY.HEADING}
      </h2>
      <p className={styles.code}>{recoveryCode}</p>
      <p className={styles.hint}>{SHELL_TEXTS.RECOVERY.HINT}</p>
      <PrimaryButton onClick={onStart}>{SHELL_TEXTS.RECOVERY.START}</PrimaryButton>
    </section>
  );
}
