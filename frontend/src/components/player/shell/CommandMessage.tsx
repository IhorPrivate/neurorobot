import type { ReactElement } from 'react';

import styles from './CommandMessage.module.scss';

/** Props of `CommandMessage`. */
export interface CommandMessageProps {
  message: string | null;
}

/** The pupil's text of a refused or failed command; nothing while there is none. */
export function CommandMessage({ message }: CommandMessageProps): ReactElement | null {
  if (message === null) return null;
  return (
    <p className={styles.message} role="alert">
      {message}
    </p>
  );
}
