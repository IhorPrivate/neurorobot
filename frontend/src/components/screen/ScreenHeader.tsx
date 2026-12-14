import type { ReactElement } from 'react';

import { SCREEN_TEXTS } from '@/constants/screenTexts';

import styles from './ScreenHeader.module.scss';

/** Props of `ScreenHeader`. */
export interface ScreenHeaderProps {
  worldTitle: string | null;
  stageLabel: string | null;
  joinCode: string | null;
}

/** Title of the projector page with the world, the stage and the join code. */
export function ScreenHeader({ worldTitle, stageLabel, joinCode }: ScreenHeaderProps): ReactElement {
  return (
    <div className={styles.header}>
      <h1 className={styles.title}>{SCREEN_TEXTS.TITLE}</h1>
      {worldTitle === null ? null : <span className={styles.meta}>{worldTitle}</span>}
      {stageLabel === null ? null : <span className={styles.meta}>{stageLabel}</span>}
      {joinCode === null ? null : (
        <span className={styles.code}>
          {SCREEN_TEXTS.JOIN_CODE}: <strong className={styles.codeValue}>{joinCode}</strong>
        </span>
      )}
    </div>
  );
}
