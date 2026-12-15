import { usePlayerCommand } from '@/hooks/usePlayerCommand';
import { type LiveAttempt, usePlayerContext } from '@/context/PlayerContext';
import { startAttempt } from '@/services/attemptService';
import type { ApiProblem } from '@/services/httpClient';
import type { StartAttemptResponse } from '@/types';
import { attemptsLeft } from '@/utils/attemptView';

/** Result of `useAttemptRun`. */
export interface UseAttemptRunResult {
  start: () => Promise<void>;
  /** The running attempt, fed by attempt events. */
  live: LiveAttempt | null;
  attemptsLeft: number;
  pending: boolean;
  error: ApiProblem | null;
  /** Pupil text of the last refusal or failure; null when there is none. */
  message: string | null;
}

/**
 * Starting and following a scored run. The run is the server's: only the steps that arrive are shown.
 *
 * @returns `start`, the live attempt, the attempts left and the request state
 */
export function useAttemptRun(): UseAttemptRunResult {
  const { snapshot, liveAttempt, dispatch } = usePlayerContext();
  const command = usePlayerCommand<null, StartAttemptResponse>({
    send: (_input, envelope) => startAttempt(envelope),
    stateVersionOf: (response) => response.stateVersion,
    onSuccess: (response) => {
      const { attempt } = response;
      dispatch({
        type: 'state/patched',
        stateVersion: response.stateVersion,
        patch: {
          activeAttempt: {
            id: attempt.id,
            stageNo: attempt.stageNo,
            attemptNo: attempt.attemptNo,
            modelId: attempt.modelId,
            stepNo: 0,
            state: response.initialState,
          },
        },
      });
    },
  });
  const stage = snapshot?.stages.find((s) => s.stageNo === snapshot.stage);
  const { run } = command;
  return {
    start: async () => {
      await run(null);
    },
    live: liveAttempt,
    attemptsLeft: attemptsLeft(stage),
    pending: command.pending,
    error: command.error,
    message: command.message,
  };
}
