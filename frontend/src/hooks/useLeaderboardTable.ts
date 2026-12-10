import { UI_TEXTS } from '@/constants/uiTexts';
import type { LeaderboardView } from '@/types';
import { formatScore } from '@/utils/scoreFormat';

/** Which table of the board is shown. */
export type LeaderboardKind = 'overall' | 'quality' | 'speed';

/** Input of `useLeaderboardTable`: the props of `LeaderboardTable`. */
export interface UseLeaderboardTableInput {
  board: LeaderboardView;
  table: LeaderboardKind;
  highlightParticipantId: string | null;
  limit: number | null;
}

/** One row as the component draws it. */
export interface LeaderboardRowView {
  key: string;
  position: number;
  alias: string;
  robotName: string;
  score: string;
  highlighted: boolean;
}

/** View model of `LeaderboardTable`. */
export interface LeaderboardTableView {
  caption: string;
  /** `Предварительно` while the board is preliminary, `Итог` when final, otherwise empty. */
  status: string;
  rows: LeaderboardRowView[];
  empty: boolean;
}

const CAPTIONS: Record<LeaderboardKind, string> = {
  overall: UI_TEXTS.BOARD.OVERALL,
  quality: UI_TEXTS.BOARD.QUALITY,
  speed: UI_TEXTS.BOARD.SPEED,
};

/**
 * Rows of one table of a leaderboard, ordered by place, cut to `limit`.
 *
 * @param input - the board, the table, the participant to mark and the row limit
 * @returns caption, status label and formatted rows
 */
export function useLeaderboardTable(input: UseLeaderboardTableInput): LeaderboardTableView {
  const { board, table, highlightParticipantId, limit } = input;
  const source =
    table === 'overall'
      ? board.overall.map((row) => ({ ...row, value: row.overallScore }))
      : board[table].map((row) => ({ ...row }));
  const ordered = source.toSorted((a, b) => a.position - b.position);
  const rows = (limit === null ? ordered : ordered.slice(0, Math.max(limit, 0))).map((row) => ({
    key: row.participantId,
    position: row.position,
    alias: row.alias,
    robotName: row.robotName,
    score: formatScore(row.value),
    highlighted: row.participantId === highlightParticipantId,
  }));
  return {
    caption: CAPTIONS[table],
    status: board.preliminary ? UI_TEXTS.BOARD.PRELIMINARY : board.final ? UI_TEXTS.BOARD.FINAL : '',
    rows,
    empty: rows.length === 0,
  };
}
