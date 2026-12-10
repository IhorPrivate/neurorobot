import { FEATURE } from '@/constants/features';
import type { ApiProblem } from '@/services/httpClient';
import type { ArchitectureOptionDto } from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/** Result of `useArchitectureEditor`. */
export interface UseArchitectureEditorResult {
  /** Architectures the level allows. */
  options: ArchitectureOptionDto[];
  /** Hidden layer sizes of the current model. */
  current: number[];
  apply: (hiddenLayerSizes: number[]) => Promise<void>;
  pending: boolean;
  error: ApiProblem | null;
}

/**
 * Choice of the hidden layers of the model.
 *
 * @returns the options, the current choice, `apply` and its request state
 * @throws Error not implemented in the skeleton: feature/13-player-app
 */
export function useArchitectureEditor(): UseArchitectureEditorResult {
  return notImplemented(FEATURE.PLAYER_APP);
}
