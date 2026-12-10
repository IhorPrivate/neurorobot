import { FEATURE } from '@/constants/features';
import type { LiveTraining } from '@/context/PlayerContext';
import type { ApiProblem } from '@/services/httpClient';
import type { ShopItemDto, StrategyViewDto, TrainingJobDto, TrainingStrategy } from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/** Result of `useTraining`. */
export interface UseTrainingResult {
  /** Training packs of the shop. */
  packs: ShopItemDto[];
  strategies: StrategyViewDto[];
  start: (packKey: string, strategy: TrainingStrategy) => Promise<void>;
  /** The unfinished job, fed by training events. */
  live: LiveTraining | null;
  /** The last finished job. */
  last: TrainingJobDto | null;
  pending: boolean;
  error: ApiProblem | null;
}

/**
 * Buying and following a training job.
 *
 * @returns packs, strategies, `start`, the live and the last job, and the request state
 * @throws Error not implemented in the skeleton: feature/13-player-app
 */
export function useTraining(): UseTrainingResult {
  return notImplemented(FEATURE.PLAYER_APP);
}
