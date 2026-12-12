import type { ReactElement } from 'react';

import { PrimaryButton } from '@/components/layout/PrimaryButton';
import { SHELL_TEXTS } from '@/constants/playerTexts';

import styles from './PlayerLoadState.module.scss';

/** Props of `PlayerLoadState`. */
export interface PlayerLoadStateProps {
  kind: 'loading' | 'error';
  onRetry: () => void;
}

/** Text instead of the play page while the first snapshot is loading or could not be loaded. */
export function PlayerLoadState({ kind, onRetry }: PlayerLoadStateProps): ReactElement {
  if (kind === 'loading') {
    return (
      <p className={styles.state} role="status">
        {SHELL_TEXTS.LOADING}
      </p>
    );
  }
  return (
    <div className={styles.state} role="alert">
      <h1 className={styles.title}>{SHELL_TEXTS.LOAD_FAILED}</h1>
      <p className={styles.hint}>{SHELL_TEXTS.LOAD_FAILED_HINT}</p>
      <PrimaryButton onClick={onRetry}>{SHELL_TEXTS.RETRY}</PrimaryButton>
    </div>
  );
}
