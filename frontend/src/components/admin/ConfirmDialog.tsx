import type { ReactElement } from 'react';

import { BottomSheet } from '@/components/layout/BottomSheet';
import { PrimaryButton } from '@/components/layout/PrimaryButton';
import { ADMIN_TEXTS } from '@/constants/adminTexts';
import type { ConfirmView } from '@/hooks/useSessionPanel';

import styles from './ConfirmDialog.module.scss';

/** Asks the teacher to confirm a command that cannot be taken back; dismissing sends nothing. */
export function ConfirmDialog({ open, title, text, pending, onConfirm, onCancel }: ConfirmView): ReactElement {
  return (
    <BottomSheet open={open} title={title} onClose={onCancel}>
      <p className={styles.text}>{text}</p>
      <div className={styles.buttons}>
        <PrimaryButton variant="danger" pending={pending} onClick={onConfirm}>
          {ADMIN_TEXTS.CONFIRM.YES}
        </PrimaryButton>
        <PrimaryButton variant="secondary" onClick={onCancel}>
          {ADMIN_TEXTS.CONFIRM.NO}
        </PrimaryButton>
      </div>
    </BottomSheet>
  );
}
