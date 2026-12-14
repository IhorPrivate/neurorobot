import { STAGE_TITLES } from '@/constants/playerTexts';
import { usePlayerContext } from '@/context/PlayerContext';
import type { ModelDto, StageScoreDto } from '@/types';

/** View model of the waiting view. */
export interface UseWaitingResult {
  stageTitle: string;
  /** The pupil's best result of the stage; null when no scored attempt exists. */
  best: StageScoreDto | null;
  model: ModelDto | null;
}

/**
 * Waiting for the teacher after a finished level.
 *
 * @returns the stage, the best result and the model to show read-only
 */
export function useWaiting(): UseWaitingResult {
  const { snapshot } = usePlayerContext();
  const stage = snapshot?.stage === 1 || snapshot?.stage === 2 ? snapshot.stage : null;
  return {
    stageTitle: stage === null ? '' : STAGE_TITLES[stage],
    best: stage === null ? null : (snapshot?.scores.stages.find((score) => score.stageNo === stage) ?? null),
    model: snapshot?.currentModel ?? null,
  };
}
