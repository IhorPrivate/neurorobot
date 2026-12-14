import { ADMIN_BOARD_TEXTS } from '@/constants/adminBoardTexts';
import { ROUTES } from '@/constants/routes';
import { useAdminContext } from '@/context/AdminContext';
import type { LeaderboardView } from '@/types';

const T = ADMIN_BOARD_TEXTS.LEADERBOARD;

/** View model of `AdminLeaderboardPage`. */
export type UseAdminLeaderboardResult =
  | { kind: 'loading'; title: string; text: string }
  | { kind: 'none'; title: string; text: string; homePath: string; homeLabel: string }
  | { kind: 'ready'; title: string; board: LeaderboardView };

/**
 * The three tables of the session's leaderboard, or the reason there are none.
 *
 * @returns loading, no session, or the board
 */
export function useAdminLeaderboard(): UseAdminLeaderboardResult {
  const { dashboard, loading } = useAdminContext();
  if (dashboard === null) {
    return loading
      ? { kind: 'loading', title: T.TITLE, text: T.LOADING }
      : { kind: 'none', title: T.TITLE, text: T.NO_SESSION, homePath: ROUTES.ADMIN, homeLabel: T.HOME };
  }
  return {
    kind: 'ready',
    title: T.TITLE,
    board: dashboard.leaderboard,
  };
}
