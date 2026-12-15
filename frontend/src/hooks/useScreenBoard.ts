import { useCallback, useMemo, useReducer, useRef, useState } from 'react';

import { SCREEN_SOCKET_REFUSED_AFTER } from '@/constants/screenTexts';
import type { ScreenContextValue } from '@/context/ScreenContext';
import { useScreenAccess } from '@/hooks/useScreenAccess';
import type { SnapshotSyncOptions } from '@/hooks/useSnapshotSync';
import { ApiProblem, isApiProblem } from '@/services/httpClient';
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
  /** Counts failed socket opens; see the socket refusal rule of `useScreenBoard`. */
  onFailedOpens: (failures: number) => void;
}

/** The refusal a socket gets for a cookie it does not accept: shown as "not connected", like a refused token. */
const SOCKET_REFUSED = new ApiProblem({ type: 'about:blank', title: 'Socket refused', status: 401, code: 'UNAUTHENTICATED' });

/**
 * The provider logic of `ScreenContext`: token exchange, fetch, realtime subscription, leaderboard gap rule.
 * Socket refusal rule: after `SCREEN_SOCKET_REFUSED_AFTER` failed opens in a row, with a REST read of the
 * session that succeeded after the first of them, the socket is refused (only the teacher cookie, which REST
 * accepts and the screen socket does not): the access counts as lost, which closes the socket and shows the
 * "not connected" text. A failing REST read (server or network down) never trips it; a successful open resets it.
 *
 * @param sessionId - id of the session
 * @returns the value `ScreenProvider` publishes, with the destinations and sync options of the socket
 */
export function useScreenBoard(sessionId: string): UseScreenBoardResult {
  const access = useScreenAccess(sessionId);
  const [state, dispatch] = useReducer(screenBoardReducer, INITIAL_SCREEN_BOARD);
  const [lost, setLost] = useState<ApiProblem | null>(null);
  const probe = useRef({ failures: 0, restOk: false });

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

  const onFailedOpens = useCallback(
    (failures: number): void => {
      if (failures === 0) {
        probe.current = { failures: 0, restOk: false };
        return;
      }
      const current = probe.current;
      current.failures = failures;
      const decide = (): void => {
        if (probe.current === current && current.restOk && current.failures >= SCREEN_SOCKET_REFUSED_AFTER) setLost(SOCKET_REFUSED);
      };
      if (current.restOk) {
        decide();
        return;
      }
      getScreenSession(sessionId).then(
        () => {
          current.restOk = true;
          decide();
        },
        () => undefined,
      );
    },
    [sessionId],
  );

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
    onFailedOpens,
  };
}
