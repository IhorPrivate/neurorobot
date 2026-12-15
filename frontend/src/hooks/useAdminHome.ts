import { ADMIN_BOARD_TEXTS } from '@/constants/adminBoardTexts';
import { ROUTES } from '@/constants/routes';
import { useAdminContext } from '@/context/AdminContext';

/** View model of `AdminHomePage`. */
export interface UseAdminHomeResult {
  /** The participant table and the analytics are shown below the session panel. */
  showBoard: boolean;
  leaderboardPath: string;
  leaderboardLabel: string;
}

/**
 * What the home page shows besides the session panel: the board of a lobby, running or finished session.
 *
 * @returns whether to show the board and the leaderboard link
 */
export function useAdminHome(): UseAdminHomeResult {
  const { dashboard } = useAdminContext();
  const status = dashboard?.session.status;
  return {
    showBoard: status === 'LOBBY' || status === 'ACTIVE' || status === 'FINISHED',
    leaderboardPath: ROUTES.ADMIN_LEADERBOARD,
    leaderboardLabel: ADMIN_BOARD_TEXTS.LEADERBOARD.OPEN,
  };
}
