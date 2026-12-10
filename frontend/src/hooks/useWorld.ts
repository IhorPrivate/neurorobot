import { FEATURE } from '@/constants/features';
import type { WorldContextValue } from '@/context/WorldContext';
import { notImplemented } from '@/utils/notImplemented';

/**
 * The world of the current session with its lookup helpers.
 *
 * @returns the value of `WorldContext`
 * @throws Error not implemented in the skeleton: feature/05-ui-kit
 */
export function useWorld(): WorldContextValue {
  return notImplemented(FEATURE.UI_KIT);
}
