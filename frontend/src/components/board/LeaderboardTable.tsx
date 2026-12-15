import { UI_TEXTS } from '@/constants/uiTexts';
import { type LeaderboardKind, useLeaderboardTable } from '@/hooks/useLeaderboardTable';
import type { LeaderboardView } from '@/types';

import styles from './LeaderboardTable.module.scss';

/** Which table of the board is shown. */
export type LeaderboardTableKind = LeaderboardKind;

/** Props of `LeaderboardTable`. */
export interface LeaderboardTableProps {
  board: LeaderboardView;
  table: LeaderboardTableKind;
  /** Row of this participant is marked with `aria-current`. */
  highlightParticipantId?: string | null;
  /** Show only the first rows; default all. */
  limit?: number;
  /** Default `phone`; `projector` uses large type. */
  variant?: 'phone' | 'projector';
}

/** One table of the leaderboard with its caption and the Попередньо / Підсумок label. */
export function LeaderboardTable({ board, table, highlightParticipantId = null, limit, variant = 'phone' }: LeaderboardTableProps) {
  const view = useLeaderboardTable({ board, table, highlightParticipantId, limit: limit ?? null });
  return (
    <table className={styles.table} data-variant={variant}>
      <caption className={styles.caption}>
        {view.caption}
        {view.status === '' ? null : <span className={styles.status}>{view.status}</span>}
      </caption>
      <thead>
        <tr>
          <th scope="col">{UI_TEXTS.BOARD.COLUMN_PLACE}</th>
          <th scope="col">{UI_TEXTS.BOARD.COLUMN_PLAYER}</th>
          <th scope="col">{UI_TEXTS.BOARD.COLUMN_ROBOT}</th>
          <th scope="col" className={styles.number}>
            {UI_TEXTS.BOARD.COLUMN_SCORE}
          </th>
        </tr>
      </thead>
      <tbody>
        {view.empty ? (
          <tr>
            <td colSpan={4} className={styles.empty}>
              {UI_TEXTS.BOARD.EMPTY}
            </td>
          </tr>
        ) : (
          view.rows.map((row) => (
            <tr key={row.key} className={styles.row} aria-current={row.highlighted ? 'true' : undefined}>
              <td className={styles.number}>{row.position}</td>
              <td>{row.alias}</td>
              <td>{row.robotName}</td>
              <td className={styles.number}>{row.score}</td>
            </tr>
          ))
        )}
      </tbody>
    </table>
  );
}
