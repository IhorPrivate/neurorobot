import { useState } from 'react';

import { usePlayerContext } from '@/context/PlayerContext';
import { TRAINER_TEXTS } from '@/constants/trainerTexts';
import { useControlLock } from '@/hooks/useControlLock';
import { useModelDiff } from '@/hooks/useModelDiff';
import { usePlayerPermissions } from '@/hooks/usePlayerPermissions';
import { useTraining } from '@/hooks/useTraining';
import { useTrainingCurve } from '@/hooks/useTrainingCurve';
import { useWorld } from '@/hooks/useWorld';
import type { ModelArchitecture, ModelDiffResponse, ModelParameters, TrainingStrategy } from '@/types';
import { disabledReason } from '@/utils/playerGuards';
import {
  buildOutcomeView,
  buildPackViews,
  buildProgressView,
  buildStrategyViews,
  diffSummaryText,
  firstAllowedStrategy,
  firstFreePack,
  type OutcomeView,
  type PackView,
  type ProgressView,
  type CurvePoint,
  type StrategyOptionView,
} from '@/utils/trainingView';

/** Before and after of a completed job. */
export interface TrainingDiffView {
  loading: boolean;
  diff: ModelDiffResponse | null;
  summaryText: string | null;
  graph: { architecture: ModelArchitecture; parameters: ModelParameters } | null;
}

/** Reward chart of the last finished job, read from `getTrainingJob`. */
export interface FinishedCurveView {
  loading: boolean;
  /** Null while loading or after a failed read: the summary is shown without the chart. */
  points: CurvePoint[] | null;
}

/** Result of `useTrainingPanel`: everything `TrainingPanel` draws. */
export interface UseTrainingPanelResult {
  packs: PackView[];
  strategies: StrategyOptionView[];
  onPickPack: (key: string) => void;
  onPickStrategy: (strategy: TrainingStrategy) => void;
  onStart: () => void;
  /** Why the start button is off; null when it works. */
  startReason: string | null;
  pending: boolean;
  message: string | null;
  /** Unfinished job; null when none. */
  progress: ProgressView | null;
  chartPoints: Array<{ toEpisode: number; meanReward: number; successRate: number }>;
  /** Outcome of the last finished job while no job runs; null otherwise. */
  outcome: OutcomeView | null;
  diff: TrainingDiffView | null;
  /** Chart of the last finished job; null while a job runs or without a finished job with episodes. */
  curve: FinishedCurveView | null;
}

const NO_POINTS: UseTrainingPanelResult['chartPoints'] = [];

/**
 * Use case of the training panel: choose a pack and a strategy, start, follow, read the result.
 *
 * @returns the view model of `TrainingPanel`
 */
export function useTrainingPanel(): UseTrainingPanelResult {
  const training = useTraining();
  const { snapshot } = usePlayerContext();
  const { level } = useWorld();
  const lock = useControlLock();
  const permissions = usePlayerPermissions();
  const [packKey, setPackKey] = useState<string | null>(null);
  const [strategy, setStrategy] = useState<TrainingStrategy | null>(null);

  const balance = snapshot?.walletBalance ?? 0;
  const allowed = (snapshot === null ? null : level(snapshot.stage))?.allowedStrategies ?? [];
  const running = training.live !== null;

  const allPacks = buildPackViews(training.packs, balance, null);
  const chosenKey = packKey !== null && allPacks.some((p) => p.key === packKey) ? packKey : firstFreePack(allPacks);
  const packs = buildPackViews(training.packs, balance, chosenKey);
  const allStrategies = buildStrategyViews(training.strategies, allowed, null);
  const chosenStrategy =
    strategy !== null && allStrategies.some((s) => s.strategy === strategy && s.disabledReason === null)
      ? strategy
      : firstAllowedStrategy(allStrategies);
  const strategies = buildStrategyViews(training.strategies, allowed, chosenStrategy);

  const chosenPack = packs.find((p) => p.key === chosenKey) ?? null;
  const startReason =
    disabledReason(lock, permissions.canTrain) ??
    (running ? TRAINER_TEXTS.TRAINING.BUSY : null) ??
    (chosenPack === null ? TRAINER_TEXTS.TRAINING.NO_PACK_CHOSEN : chosenPack.disabledReason) ??
    (chosenStrategy === null ? TRAINER_TEXTS.TRAINING.NO_STRATEGY_CHOSEN : null);

  const last = training.last;
  const completedLast = !running && last?.status === 'COMPLETED' && last.outputModelId !== null ? last : null;
  const diffState = useModelDiff(completedLast?.inputModelId, completedLast?.outputModelId ?? undefined, completedLast !== null);
  const curveJobId = !running && last !== null && last.completedEpisodes > 0 ? last.id : null;
  const curve = useTrainingCurve(curveJobId);
  const current = snapshot?.currentModel ?? null;
  let diff: TrainingDiffView | null = null;
  if (completedLast !== null) {
    diff = {
      loading: diffState.loading,
      diff: diffState.diff,
      summaryText: diffState.diff === null ? null : diffSummaryText(diffState.diff),
      graph:
        current !== null && diffState.diff?.toModelId === current.id
          ? { architecture: current.architecture, parameters: current.parameters }
          : null,
    };
  }

  const live = training.live;
  return {
    packs,
    strategies,
    onPickPack: setPackKey,
    onPickStrategy: setStrategy,
    onStart: () => {
      if (chosenKey !== null && chosenStrategy !== null) void training.start(chosenKey, chosenStrategy);
    },
    startReason,
    pending: training.pending,
    message: training.message,
    progress: live === null ? null : buildProgressView(live.status, live.completedEpisodes, live.requestedEpisodes),
    chartPoints: live?.curve ?? NO_POINTS,
    outcome: !running && last !== null ? buildOutcomeView(last) : null,
    diff,
    curve: curveJobId === null ? null : curve,
  };
}
