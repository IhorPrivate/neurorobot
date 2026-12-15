import { useMemo } from 'react';

import type { GridScene } from '@/types';
import { parseGridScene } from '@/utils/gridScene';

/**
 * Validates the open `scene` object of a level or replay as the grid scene of robotics-world-v1.md.
 *
 * @param scene - `WorldLevelViewDto.scene` or `AttemptReplay.scene`
 * @returns the scene, or null when the shape is not a valid `GridScene`
 */
export function useGridScene(scene: unknown): GridScene | null {
  return useMemo(() => parseGridScene(scene), [scene]);
}
