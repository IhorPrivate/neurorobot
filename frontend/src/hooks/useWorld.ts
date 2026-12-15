import { useWorldContext, type WorldContextValue } from '@/context/WorldContext';

/**
 * The world of the current session with its lookup helpers.
 *
 * @returns the value of `WorldContext`
 * @throws Error outside a `WorldProvider`
 */
export function useWorld(): WorldContextValue {
  return useWorldContext();
}
