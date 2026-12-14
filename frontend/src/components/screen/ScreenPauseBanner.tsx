import type { ReactElement } from 'react';

import { SCREEN_TEXTS } from '@/constants/screenTexts';

import styles from './ScreenPauseBanner.module.scss';

/** Props of `ScreenPauseBanner`. */
export interface ScreenPauseBannerProps {
  /** The teacher's message, shown as plain text. */
  message: string | null;
}

/** Banner of a paused session. */
export function ScreenPauseBanner({ message }: ScreenPauseBannerProps): ReactElement {
  return (
    <div className={styles.banner} role="status" aria-live="polite">
      <strong className={styles.title}>{SCREEN_TEXTS.PAUSED}</strong>
      {message === null || message === '' ? null : <span className={styles.message}>{message}</span>}
    </div>
  );
}
