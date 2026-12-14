import { useCallback, useState } from 'react';

import { PROBLEM_TEXTS } from '@/constants/playerTexts';
import { usePlayerContext } from '@/context/PlayerContext';
import { useControlLock } from '@/hooks/useControlLock';
import { useStageComplete } from '@/hooks/useStageComplete';
import { canCompleteStage } from '@/utils/playerScreen';

/** View model of the "I finished the level" control. */
export interface UseStageCompleteControlResult {
  visible: boolean;
  /** The second step: the pupil must confirm, the action cannot be undone. */
  confirming: boolean;
  ask: () => void;
  cancel: () => void;
  confirm: () => void;
  pending: boolean;
  message: string | null;
  disabledReason: string | null;
}

/**
 * Two-step confirmation of finishing the level.
 *
 * @returns what `StageCompleteControl` draws
 */
export function useStageCompleteControl(): UseStageCompleteControlResult {
  const { snapshot } = usePlayerContext();
  const lock = useControlLock();
  const { complete, pending, message } = useStageComplete();
  const [confirming, setConfirming] = useState(false);

  const ask = useCallback(() => {
    setConfirming(true);
  }, []);
  const cancel = useCallback(() => {
    setConfirming(false);
  }, []);
  const confirm = useCallback(() => {
    void complete().then(() => {
      setConfirming(false);
    });
  }, [complete]);

  let disabledReason: string | null = null;
  if (lock.locked) disabledReason = lock.reason;
  else if (snapshot?.activeAttempt != null) disabledReason = PROBLEM_TEXTS.ATTEMPT_RUNNING;
  else if (snapshot?.activeTraining != null) disabledReason = PROBLEM_TEXTS.TRAINING_ACTIVE;

  return {
    visible: canCompleteStage(snapshot),
    confirming,
    ask,
    cancel,
    confirm,
    pending,
    message,
    disabledReason,
  };
}
