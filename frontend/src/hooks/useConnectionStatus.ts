import { type ConnectionContextValue, useConnectionContext } from '@/context/ConnectionContext';

/**
 * Connection and synchronisation state of the current route tree.
 *
 * @returns the value of `ConnectionContext`
 * @throws Error outside a `ConnectionProvider`
 */
export function useConnectionStatus(): ConnectionContextValue {
  return useConnectionContext();
}
