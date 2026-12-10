import { FEATURE } from '@/constants/features';
import type { GridScene } from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/**
 * Validates the open `scene` object of a level or replay as the grid scene of robotics-world-v1.md.
 *
 * @param scene - `WorldLevelViewDto.scene` or `AttemptReplay.scene`
 * @returns the scene, or null when the shape is not a valid `GridScene`
 * @throws Error not implemented in the skeleton: feature/05-ui-kit
 */
export function useGridScene(scene: unknown): GridScene | null {
  return notImplemented(FEATURE.UI_KIT, scene);
}
