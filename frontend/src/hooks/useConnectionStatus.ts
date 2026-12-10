import { FEATURE } from '@/constants/features';
import type { ConnectionContextValue } from '@/context/ConnectionContext';
import { notImplemented } from '@/utils/notImplemented';

/**
 * Connection and synchronisation state of the current route tree.
 *
 * @returns the value of `ConnectionContext`
 * @throws Error not implemented in the skeleton: feature/05-ui-kit
 */
export function useConnectionStatus(): ConnectionContextValue {
  return notImplemented(FEATURE.UI_KIT);
}
