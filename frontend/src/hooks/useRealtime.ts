import { useEffect, useRef, useState } from 'react';

import { type ConnectionStatus, createRealtimeClient, type RealtimeRole } from '@/services/realtimeClient';
import type { NeuroRobotEvent } from '@/types';

/** Result of `useRealtime`. */
export interface UseRealtimeResult {
  /** State of the socket. */
  status: ConnectionStatus;
}

/**
 * Connects the realtime client of a role, subscribes to the destinations and cleans up on unmount.
 *
 * @param role - role of the connection
 * @param destinations - destinations of events.md to subscribe to
 * @param onEvent - receives every parsed event of those destinations
 * @param onFailedOpens - receives the count of failed opens in a row (0 after a successful open)
 * @returns the connection status
 */
export function useRealtime(
  role: RealtimeRole,
  destinations: readonly string[],
  onEvent: (event: NeuroRobotEvent) => void,
  onFailedOpens?: (failures: number) => void,
): UseRealtimeResult {
  const [status, setStatus] = useState<ConnectionStatus>('idle');
  const handler = useRef(onEvent);
  const failed = useRef(onFailedOpens);
  const destinationKey = destinations.join('\n');

  useEffect(() => {
    handler.current = onEvent;
    failed.current = onFailedOpens;
  });

  useEffect(() => {
    const client = createRealtimeClient(role, (failures) => failed.current?.(failures));
    const stopStatus = client.onStatus(setStatus);
    const stops = destinationKey
      .split('\n')
      .filter((destination) => destination !== '')
      .map((destination) =>
        client.subscribe(destination, (event) => {
          handler.current(event);
        }),
      );
    client.connect();
    return () => {
      stops.forEach((stop) => {
        stop();
      });
      stopStatus();
      client.disconnect();
      setStatus('idle');
    };
  }, [role, destinationKey]);

  return { status };
}
