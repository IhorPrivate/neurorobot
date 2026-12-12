import { useCallback, useMemo, useReducer, useState } from 'react';

import type { ScreenContextValue } from '@/context/ScreenContext';
import { useScreenAccess } from '@/hooks/useScreenAccess';
import type { SnapshotSyncOptions } from '@/hooks/useSnapshotSync';
import { type ApiProblem, isApiProblem } from '@/services/httpClient';
import { screenTopic, sessionTopic } from '@/services/realtimeClient';
import { getLeaderboard, getScreenSession } from '@/services/screenService';
import type { NeuroRobotEvent } from '@/types';
import { INITIAL_SCREEN_BOARD, screenBoardReducer, screenEventAction } from '@/utils/screenState';
import { isFatalScreenStatus } from '@/utils/screenView';

/** What `ScreenProvider` needs: the context value and the arguments of the live connection. */
export interface UseScreenBoardResult extends ScreenContextValue {
  /** Topics of the session and of the screen. */
  destinations: readonly string[];
  /** Fetch and apply functions of the screen role. */
  sync: SnapshotSyncOptions;
}

/**
 * The provider logic of `ScreenContext`: token exchange, fetch, realtime subscription, leaderboard gap rule.
 *
 * @param sessionId - id of the session
 * @returns the value `ScreenProvider` publishes, with the destinations and sync options of the socket
 */
export function useScreenBoard(sessionId: string): UseScreenBoardResult {
  const access = useScreenAccess(sessionId);
  const [state, dispatch] = useReducer(screenBoardReducer, INITIAL_SCREEN_BOARD);
  const [lost, setLost] = useState<ApiProblem | null>(null);

  const fetchSnapshot = useCallback(async () => {
    const [session, board] = await Promise.allSettled([getScreenSession(sessionId), getLeaderboard(sessionId)]);
    for (const result of [session, board]) {
      if (result.status === 'rejected' && isApiProblem(result.reason) && isFatalScreenStatus(result.reason.status)) {
        setLost(result.reason);
        throw result.reason;
      }
    }
    if (session.status === 'rejected') throw session.reason;
    const leaderboard = board.status === 'fulfilled' ? board.value : null;
    dispatch({ type: 'snapshot/loaded', screen: session.value, leaderboard });
    return {
      sessionVersion: session.value.session.version,
      stateVersion: null,
      leaderboardVersion: leaderboard?.version ?? null,
    };
  }, [sessionId]);

  const applyEvent = useCallback((event: NeuroRobotEvent): void => {
    const action = screenEventAction(event);
    if (action !== null) dispatch(action);
  }, []);

  const sync = useMemo<SnapshotSyncOptions>(
    () => ({ fetchSnapshot, applyEvent, refetchOnSessionEvent: true }),
    [fetchSnapshot, applyEvent],
  );
  const destinations = useMemo(() => [sessionTopic(sessionId), screenTopic(sessionId)], [sessionId]);

  return {
    screen: state.screen,
    leaderboard: state.leaderboard,
    authorised: access.authorised && lost === null,
    error: lost ?? access.error,
    destinations,
    sync,
  };
}
