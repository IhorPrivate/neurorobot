import type { ReactNode } from 'react';

import { PrimaryButton } from '@/components/layout/PrimaryButton';
import { UI_TEXTS } from '@/constants/uiTexts';
import { useBottomSheet } from '@/hooks/useBottomSheet';

import styles from './BottomSheet.module.scss';

/** Props of `BottomSheet`. */
export interface BottomSheetProps {
  open: boolean;
  title: string;
  onClose: () => void;
  children: ReactNode;
}

/** Modal panel that fills the bottom of a phone screen; renders nothing while closed. */
export function BottomSheet({ open, title, onClose, children }: BottomSheetProps) {
  const { titleId, setDialog, onKeyDown } = useBottomSheet({ onClose });
  if (!open) return null;
  return (
    <div className={styles.backdrop}>
      <div
        ref={setDialog}
        className={styles.sheet}
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        tabIndex={-1}
        onKeyDown={onKeyDown}
      >
        <header className={styles.header}>
          <h2 id={titleId} className={styles.title}>
            {title}
          </h2>
          <PrimaryButton variant="secondary" onClick={onClose}>
            {UI_TEXTS.COMMON.CLOSE}
          </PrimaryButton>
        </header>
        <div className={styles.body}>{children}</div>
      </div>
    </div>
  );
}
