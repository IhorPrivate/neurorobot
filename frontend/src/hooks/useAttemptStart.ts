import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import { usePlayerContext } from '@/context/PlayerContext';
import { useAttemptRun } from '@/hooks/useAttemptRun';
import { useControlLock } from '@/hooks/useControlLock';
import { usePlayerPermissions } from '@/hooks/usePlayerPermissions';
import { disabledReason } from '@/utils/playerGuards';

/** View model of `AttemptStartAction`: the start button of the bottom action area. */
export interface UseAttemptStartResult {
  label: string;
  onClick: () => void;
  pending: boolean;
  /** Why the button is off; null when it works. */
  disabledReason: string | null;
  /** Pupil text of the last refused or failed start. */
  message: string | null;
}

/**
 * Use case of "Запустить зачёт" in the bottom safe area of the Map tab (specification 14.1, R1-09):
 * the label with the attempts left, the reason it is off, the start command.
 *
 * @returns what the start button draws
 */
export function useAttemptStart(): UseAttemptStartResult {
  const { snapshot } = usePlayerContext();
  const lock = useControlLock();
  const permissions = usePlayerPermissions();
  const run = useAttemptRun();
  const stage = snapshot?.stage ?? 0;
  const running = run.live !== null && run.live.stageNo === stage && run.live.result === null;

  let reason: string | null;
  if (running) reason = T.ATTEMPT.RUNNING;
  else {
    reason = disabledReason(lock, permissions.canStartAttempt);
    if (reason === null && run.attemptsLeft === 0) reason = T.ATTEMPT.NO_ATTEMPTS_LEFT;
  }

  return {
    label: T.ATTEMPT.START_LEFT(run.attemptsLeft),
    onClick: () => {
      void run.start();
    },
    pending: run.pending,
    disabledReason: reason,
    message: run.message,
  };
}
