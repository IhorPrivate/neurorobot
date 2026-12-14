import type { ReactElement } from 'react';

import styles from './ScreenNotice.module.scss';

/** Props of `ScreenNotice`. */
export interface ScreenNoticeProps {
  text: string;
}

/** One large status line: connecting, refused, cancelled. */
export function ScreenNotice({ text }: ScreenNoticeProps): ReactElement {
  return (
    <p className={styles.notice} role="status">
      {text}
    </p>
  );
}
