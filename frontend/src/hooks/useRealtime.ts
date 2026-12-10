import { FEATURE } from '@/constants/features';
import type { ConnectionStatus, RealtimeRole } from '@/services/realtimeClient';
import type { NeuroRobotEvent } from '@/types';
import { notImplemented } from '@/utils/notImplemented';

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
 * @returns the connection status
 * @throws Error not implemented in the skeleton: feature/05-ui-kit
 */
export function useRealtime(
  role: RealtimeRole,
  destinations: readonly string[],
  onEvent: (event: NeuroRobotEvent) => void,
): UseRealtimeResult {
  return notImplemented(FEATURE.UI_KIT, role, destinations, onEvent);
}
