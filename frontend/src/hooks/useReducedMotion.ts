import { FEATURE } from '@/constants/features';
import { notImplemented } from '@/utils/notImplemented';

/**
 * Whether the user asked for reduced motion (`prefers-reduced-motion: reduce`).
 *
 * @returns true when animations must be skipped
 * @throws Error not implemented in the skeleton: feature/05-ui-kit
 */
export function useReducedMotion(): boolean {
  return notImplemented(FEATURE.UI_KIT);
}
