import type { ReactElement } from 'react';

import { LanguageSwitch } from '@/components/ui/LanguageSwitch';
import { RobotAvatar } from '@/components/robot/RobotAvatar';
import { SHELL_TEXTS } from '@/constants/playerTexts';
import type { PlayerHeaderView } from '@/hooks/usePlayPage';

import styles from './PlayerHeader.module.scss';

/** Robot, names, level, scored runs, balance and the language switch. */
export function PlayerHeader({ alias, robotName, avatar, robotState, stageTitle, attempts, balance }: PlayerHeaderView): ReactElement {
  return (
    <div className={styles.header}>
      <RobotAvatar avatar={avatar} state={robotState} size={44} title={robotName} />
      <div className={styles.names}>
        <h1 className={styles.robot}>{robotName}</h1>
        <span className={styles.alias}>{alias}</span>
        {stageTitle === null ? null : <span className={styles.stage}>{stageTitle}</span>}
      </div>
      <dl className={styles.stats}>
        {attempts === null ? null : (
          <div className={styles.stat}>
            <dt>{SHELL_TEXTS.HEADER.ATTEMPTS_LABEL}</dt>
            <dd>{attempts}</dd>
          </div>
        )}
        <div className={styles.stat}>
          <dt>{SHELL_TEXTS.HEADER.BALANCE_LABEL}</dt>
          <dd>{balance}</dd>
        </div>
      </dl>
      <div className={styles.language}>
        <LanguageSwitch />
      </div>
    </div>
  );
}
