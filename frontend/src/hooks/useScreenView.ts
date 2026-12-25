import { SCREEN_FINAL_PAGE_SIZE, SCREEN_PAGE_SIZE, SCREEN_TEXTS, SCREEN_WINNERS_MAX } from '@/constants/screenTexts';
import { useScreenContext } from '@/context/ScreenContext';
import { useBoardPager } from '@/hooks/useBoardPager';
import { useConnectionStatus } from '@/hooks/useConnectionStatus';
import { useScreenKeepAlive } from '@/hooks/useScreenKeepAlive';
import type { LeaderboardRowDto, LeaderboardView } from '@/types';
import type { ConnectionStatus } from '@/types/network';
import { pupilJoinUrl } from '@/utils/joinLink';
import {
  deckIndex,
  deniedMessage,
  headCount,
  pageBoard,
  type ScreenPhase,
  screenPhase,
  stageLabel,
  winners,
} from '@/utils/screenView';

/** Everything `ScreenPage` draws, computed. */
export interface ScreenViewModel {
  phase: ScreenPhase;
  /** Denied message, connecting text or cancelled text; else null. */
  notice: string | null;
  worldTitle: string | null;
  stageLabel: string | null;
  /** In the lobby and while active (late join). */
  joinCode: string | null;
  /** The join code in the header: while active only (the lobby shows it large). */
  headerJoinCode: string | null;
  /** In the lobby only. */
  joinUrl: string | null;
  headCount: number;
  paused: boolean;
  pauseMessage: string | null;
  /** The current page of the overall table, with both nominations. */
  board: LeaderboardView | null;
  /** Null when the table has one page. */
  pageLabel: string | null;
  /** Finished with a final board, else empty. */
  winners: LeaderboardRowDto[];
  /** Finished, the board is not final yet. */
  finalPending: boolean;
  /** `syncing` only while nothing was synced yet. */
  connection: { status: ConnectionStatus; syncing: boolean };
  /** The slide of the lesson deck shown in place of the lobby or the board; null when no presentation is on. */
  deckIndex: number | null;
}

/**
 * The one hook of `ScreenPage`: reads the context, keeps the page alive and turns the pages.
 *
 * @returns the view model of the page
 */
export function useScreenView(): ScreenViewModel {
  const { screen, leaderboard, authorised, error } = useScreenContext();
  const connection = useConnectionStatus();
  useScreenKeepAlive();
  const session = screen?.session ?? null;
  const phase = screenPhase({ authorised, errorCode: error?.code ?? null, status: session?.status ?? null });
  const pageSize = phase === 'finished' ? SCREEN_FINAL_PAGE_SIZE : SCREEN_PAGE_SIZE;
  const pager = useBoardPager(leaderboard?.overall.length ?? 0, pageSize);
  const shown = phase !== 'connecting' && phase !== 'denied' ? screen : null;
  const showsBoard = phase === 'live' || phase === 'finished' || phase === 'cancelled';
  const paused = phase === 'live' && session?.paused === true;

  let notice: string | null = null;
  if (phase === 'denied' && error !== null) notice = deniedMessage(error.code);
  else if (phase === 'connecting') notice = SCREEN_TEXTS.CONNECTING;
  else if (phase === 'cancelled') notice = SCREEN_TEXTS.CANCELLED;

  return {
    phase,
    notice,
    worldTitle: shown === null ? null : shown.worldTitle,
    stageLabel: shown === null ? null : stageLabel(shown.session.status, shown.session.stage),
    joinCode: shown !== null && (phase === 'lobby' || phase === 'live') ? shown.session.code : null,
    headerJoinCode: shown !== null && phase === 'live' ? shown.session.code : null,
    joinUrl: shown !== null && phase === 'lobby' ? pupilJoinUrl(shown.joinUrl) : null,
    headCount: screen === null ? 0 : headCount(screen, leaderboard),
    paused,
    pauseMessage: paused ? session.pauseMessage : null,
    board: showsBoard && leaderboard !== null ? pageBoard(leaderboard, pager.page, pageSize) : null,
    pageLabel: pager.pageCount > 1 ? SCREEN_TEXTS.PAGE(pager.page + 1, pager.pageCount) : null,
    winners:
      phase === 'finished' && leaderboard?.final === true ? winners(leaderboard, SCREEN_WINNERS_MAX) : [],
    finalPending: phase === 'finished' && leaderboard?.final !== true,
    connection: { status: connection.status, syncing: connection.syncing && connection.lastSyncAt === null },
    deckIndex: deckIndex(phase, screen?.presentation),
  };
}
