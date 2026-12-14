import type { ReactElement } from 'react';

import { ScreenBoard } from '@/components/screen/ScreenBoard';
import { RobotAvatar } from '@/components/robot/RobotAvatar';
import { SCREEN_TEXTS } from '@/constants/screenTexts';
import type { LeaderboardRowDto, LeaderboardView } from '@/types';
import { formatScore } from '@/utils/scoreFormat';

import styles from './ScreenFinal.module.scss';

/** Props of `ScreenFinal`. */
export interface ScreenFinalProps {
  winners: LeaderboardRowDto[];
  board: LeaderboardView | null;
  pageLabel: string | null;
  /** The final table is not frozen yet. */
  pending: boolean;
}

/** Final: the podium as one row above the overall table (left column), the nominations on the right. */
export function ScreenFinal({ winners, board, pageLabel, pending }: ScreenFinalProps): ReactElement {
  const podium =
    winners.length === 0 ? null : (
        <section className={styles.podium}>
          <h2 className={styles.title}>{SCREEN_TEXTS.WINNERS}</h2>
          <ol className={styles.list}>
            {winners.map((row) => (
              <li key={row.participantId} className={styles.winner}>
                <RobotAvatar avatar={row.avatar} state="SUCCESS" size={96} title={row.robotName} />
                <span className={styles.place}>{SCREEN_TEXTS.PLACE(row.position)}</span>
                <span className={styles.alias}>{row.alias}</span>
                <span className={styles.robot}>{row.robotName}</span>
                <span className={styles.score}>{formatScore(row.overallScore)}</span>
              </li>
            ))}
          </ol>
        </section>
      );
  return (
    <>
      {pending ? (
        <p className={styles.pending} role="status">
          {SCREEN_TEXTS.FINAL_PENDING}
        </p>
      ) : null}
      <ScreenBoard board={board} pageLabel={pageLabel} lead={podium} />
    </>
  );
}
