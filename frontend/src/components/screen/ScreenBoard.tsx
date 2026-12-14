import type { ReactElement, ReactNode } from 'react';

import { LeaderboardTable } from '@/components/board/LeaderboardTable';
import { SCREEN_NOMINATION_LIMIT } from '@/constants/screenTexts';
import { UI_TEXTS } from '@/constants/uiTexts';
import type { LeaderboardView } from '@/types';

import styles from './ScreenBoard.module.scss';

/** Props of `ScreenBoard`. */
export interface ScreenBoardProps {
  /** The current page of the overall table; null before any board exists. */
  board: LeaderboardView | null;
  /** Page label; null for one page. */
  pageLabel: string | null;
  /** Drawn above the overall table in the left column, outside the page that fades (the final podium). */
  lead?: ReactNode;
}

/** The live board: overall table (one page) on the left, quality and speed nominations on the right. */
export function ScreenBoard({ board, pageLabel, lead = null }: ScreenBoardProps): ReactElement {
  if (board === null)
    return (
      <>
        {lead}
        <p className={styles.empty}>{UI_TEXTS.BOARD.EMPTY}</p>
      </>
    );
  return (
    <>
      <div className={styles.main}>
        {lead}
        <section className={styles.overall} key={pageLabel ?? 'single'}>
          <LeaderboardTable board={board} table="overall" variant="projector" />
          {pageLabel === null ? null : <p className={styles.page}>{pageLabel}</p>}
        </section>
      </div>
      <div className={styles.nominations}>
        <LeaderboardTable board={board} table="quality" limit={SCREEN_NOMINATION_LIMIT} variant="projector" />
        <LeaderboardTable board={board} table="speed" limit={SCREEN_NOMINATION_LIMIT} variant="projector" />
      </div>
    </>
  );
}
