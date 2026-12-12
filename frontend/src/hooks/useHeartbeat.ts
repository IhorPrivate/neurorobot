import { useEffect, useRef } from 'react';

import { usePlayerContext } from '@/context/PlayerContext';
import { useConnectionStatus } from '@/hooks/useConnectionStatus';
import { isApiProblem } from '@/services/httpClient';
import { sendHeartbeat } from '@/services/participantService';

/** Heartbeat period of events.md section 5. */
export const HEARTBEAT_MS = 15_000;
const UNAUTHORISED = 401;

/**
 * Sends the heartbeat every 15 s. A version above the local snapshot's means an event was missed:
 * `resync()` then, with the socket up or down (this is also the retry of a failed resync). A 401
 * refreshes the snapshot, so that the gate redirects; a network error does nothing.
 */
export function useHeartbeat(): void {
  const { snapshot, refresh } = usePlayerContext();
  const { resync } = useConnectionStatus();
  const latest = useRef({ snapshot, refresh, resync });

  useEffect(() => {
    latest.current = { snapshot, refresh, resync };
  });

  useEffect(() => {
    const beat = async (): Promise<void> => {
      const { snapshot: local } = latest.current;
      if (local === null) return;
      try {
        const answer = await sendHeartbeat();
        const now = latest.current.snapshot;
        if (now !== null && (answer.sessionVersion > now.session.version || answer.stateVersion > now.version)) {
          void latest.current.resync();
        }
      } catch (caught: unknown) {
        if (isApiProblem(caught) && caught.status === UNAUTHORISED) void latest.current.refresh();
      }
    };
    const timer = setInterval(() => {
      void beat();
    }, HEARTBEAT_MS);
    return () => {
      clearInterval(timer);
    };
  }, []);
}
