import { ADMIN_BOARD_TEXTS } from '@/constants/adminBoardTexts';
import type { LeaderboardView } from '@/types';
import { formatScore } from '@/utils/scoreFormat';

const T = ADMIN_BOARD_TEXTS.LEADERBOARD;

/** Highest overall score (robotics-world-v1.md: the mean of two combined scores of at most 100). */
export const MAX_OVERALL_SCORE = 100;

/** Bars drawn by default: the first ten places. */
export const DEFAULT_CHART_LIMIT = 10;

/** Places named in the congratulations. */
const WINNER_COUNT = 3;

/** One bar of the chart. */
export interface LeaderboardBar {
  key: string;
  position: number;
  alias: string;
  /** Score for display, for example `72,5`. */
  score: string;
  /** Bar length in percent of the full scale, 0 to 100. */
  percent: number;
}

/** One winner of the congratulations. */
export interface LeaderboardWinner {
  key: string;
  place: string;
  alias: string;
  robotName: string;
}

/** View model of `LeaderboardChart` and `LeaderboardCongrats`. */
export interface LeaderboardChartView {
  title: string;
  bars: LeaderboardBar[];
  /** Present only when the board is final and has at least one participant. */
  congrats: { title: string; winners: LeaderboardWinner[] } | null;
}

/**
 * Overall scores as bars in place order, and the winners once the board is final.
 *
 * @param board - the session's leaderboard
 * @param limit - bars to draw, default the first ten places
 * @returns the view model; `bars` is empty for an empty board
 */
export function useLeaderboardChart(board: LeaderboardView, limit: number = DEFAULT_CHART_LIMIT): LeaderboardChartView {
  const rows = [...board.overall].sort((a, b) => a.position - b.position);
  const bars = rows.slice(0, limit).map((row) => ({
    key: row.participantId,
    position: row.position,
    alias: row.alias,
    score: formatScore(row.overallScore),
    percent: Math.min(Math.max(row.overallScore / MAX_OVERALL_SCORE, 0), 1) * 100,
  }));
  const winners = rows.slice(0, WINNER_COUNT).map((row) => ({
    key: row.participantId,
    place: T.PLACE(row.position),
    alias: row.alias,
    robotName: row.robotName,
  }));
  return {
    title: T.CHART_TITLE,
    bars,
    congrats: board.final && winners.length > 0 ? { title: T.CONGRATS_TITLE, winners } : null,
  };
}
