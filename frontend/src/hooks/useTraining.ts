import { useEffect, useMemo, useState } from 'react';

import { type LiveTraining, usePlayerContext } from '@/context/PlayerContext';
import { usePlayerCommand } from '@/hooks/usePlayerCommand';
import type { ApiProblem } from '@/services/httpClient';
import { getShopCatalogue } from '@/services/walletService';
import { startTraining } from '@/services/trainingService';
import type {
  ShopItemDto,
  StrategyViewDto,
  TrainingJobDto,
  TrainingStrategy,
  TrainResponse,
} from '@/types';
import { packItems } from '@/utils/shopView';
import { isUnfinishedStatus } from '@/utils/trainingView';

/** Result of `useTraining`. */
export interface UseTrainingResult {
  /** Training packs of the shop sold at the current stage. */
  packs: ShopItemDto[];
  strategies: StrategyViewDto[];
  start: (packKey: string, strategy: TrainingStrategy) => Promise<void>;
  /** The unfinished job, fed by training events. */
  live: LiveTraining | null;
  /** The last finished job. */
  last: TrainingJobDto | null;
  pending: boolean;
  error: ApiProblem | null;
  /** Pupil text of the last refused or failed start; null when there is none. */
  message: string | null;
}

interface Loaded {
  version: number;
  items: ShopItemDto[];
}

interface StartInput {
  packKey: string;
  strategy: TrainingStrategy;
}

const NONE: ShopItemDto[] = [];
const NO_STRATEGIES: StrategyViewDto[] = [];

/**
 * Buying and following a training job. The packs are requested again whenever the
 * participant's state version changes.
 *
 * @returns packs, strategies, `start`, the live and the last job, and the request state
 */
export function useTraining(): UseTrainingResult {
  const { snapshot, liveTraining, dispatch } = usePlayerContext();
  const version = snapshot?.version ?? null;
  const stage = snapshot?.stage ?? 0;
  const [loaded, setLoaded] = useState<Loaded | null>(null);

  useEffect(() => {
    if (version === null) return;
    let cancelled = false;
    getShopCatalogue().then(
      (response) => {
        if (!cancelled) setLoaded({ version, items: response.items });
      },
      () => {
        if (!cancelled) setLoaded((prev) => ({ version, items: prev?.items ?? NONE }));
      },
    );
    return () => {
      cancelled = true;
    };
  }, [version]);

  const command = usePlayerCommand<StartInput, TrainResponse>({
    send: (input, envelope) => startTraining({ ...envelope, packKey: input.packKey, strategy: input.strategy }),
    stateVersionOf: (response) => response.stateVersion,
    onSuccess: (response) => {
      dispatch({
        type: 'state/patched',
        stateVersion: response.stateVersion,
        patch: { walletBalance: response.walletBalance, activeTraining: response.job },
      });
    },
  });

  const packs = useMemo(() => packItems(loaded?.items ?? NONE, stage), [loaded, stage]);

  return {
    packs,
    strategies: snapshot?.world.strategies ?? NO_STRATEGIES,
    start: async (packKey, strategy) => {
      await command.run({ packKey, strategy });
    },
    live: liveTraining !== null && isUnfinishedStatus(liveTraining.status) ? liveTraining : null,
    last: snapshot?.lastTraining ?? null,
    pending: command.pending,
    error: command.error,
    message: command.message,
  };
}
