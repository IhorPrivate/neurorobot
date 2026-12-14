import type { ReactElement } from 'react';

import { SHELL_TEXTS } from '@/constants/playerTexts';

import styles from './PausedOverlay.module.scss';

/** Props of `PausedOverlay`. */
export interface PausedOverlayProps {
  paused: boolean;
  /** The teacher's message. */
  message: string;
}

/** Announces the teacher's pause; reading stays possible. The live region is always in the page. */
export function PausedOverlay({ paused, message }: PausedOverlayProps): ReactElement {
  return (
    <div role="status" aria-live="polite">
      {paused ? (
        <div className={styles.pause}>
          <strong className={styles.title}>{SHELL_TEXTS.PAUSE.TITLE}</strong>
          <span>{message}</span>
          <span className={styles.note}>{SHELL_TEXTS.PAUSE.READING_ALLOWED}</span>
        </div>
      ) : null}
    </div>
  );
}
