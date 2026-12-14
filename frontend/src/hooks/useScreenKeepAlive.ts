import { useEffect } from 'react';

import { SCREEN_POLL_MS, SCREEN_SAFETY_REFRESH_MS } from '@/constants/screenTexts';
import { useScreenContext } from '@/context/ScreenContext';
import { useConnectionStatus } from '@/hooks/useConnectionStatus';

/**
 * Keeps an unattended projector fresh: while the socket is not online it fetches at once and then
 * every 30 s (a network without WebSocket still gets the board; a rotated token is found by the
 * 401 of that fetch); while online it fetches every 30 s until the first sync and in the lobby,
 * otherwise every 5 minutes. Nothing runs without a live connection.
 */
export function useScreenKeepAlive(): void {
  const { status, resync, lastSyncAt } = useConnectionStatus();
  const { screen } = useScreenContext();
  const inLobby = screen?.session.status === 'LOBBY';
  const synced = lastSyncAt !== null;

  useEffect(() => {
    if (status === 'idle') return;
    const online = status === 'online';
    if (!online) void resync();
    const period = online && synced && !inLobby ? SCREEN_SAFETY_REFRESH_MS : SCREEN_POLL_MS;
    const timer = setInterval(() => void resync(), period);
    return () => {
      clearInterval(timer);
    };
  }, [status, synced, inLobby, resync]);
}
