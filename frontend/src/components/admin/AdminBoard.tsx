import type { ReactElement } from 'react';

import { LeaderboardTable } from '@/components/board/LeaderboardTable';
import type { LeaderboardView } from '@/types';

import styles from './AdminBoard.module.scss';

/** Props of `AdminBoard`. */
export interface AdminBoardProps {
  board: LeaderboardView;
}

/** The three tables of the session: overall, quality, speed. */
export function AdminBoard({ board }: AdminBoardProps): ReactElement {
  return (
    <div className={styles.board}>
      <LeaderboardTable board={board} table="overall" />
      <LeaderboardTable board={board} table="quality" />
      <LeaderboardTable board={board} table="speed" />
    </div>
  );
}
