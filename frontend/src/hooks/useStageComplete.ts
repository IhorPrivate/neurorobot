import { useCallback } from 'react';

import { usePlayerContext } from '@/context/PlayerContext';
import { usePlayerCommand } from '@/hooks/usePlayerCommand';
import { completeStage } from '@/services/participantService';

/** Result of `useStageComplete`. */
export interface UseStageCompleteResult {
  complete: () => Promise<void>;
  pending: boolean;
  /** Text for the pupil when the command was refused or failed. */
  message: string | null;
}

/**
 * Declares the current stage done (not reversible).
 *
 * @returns the command and its pending state
 */
export function useStageComplete(): UseStageCompleteResult {
  const { snapshot, dispatch } = usePlayerContext();
  const command = usePlayerCommand({
    send: (stage: number, envelope) => completeStage({ ...envelope, stage }),
    stateVersionOf: (response) => response.stateVersion,
    onSuccess: (response) => {
      dispatch({
        type: 'state/patched',
        stateVersion: response.stateVersion,
        patch: { participant: response.participant, stages: response.stages },
      });
    },
  });
  const { run } = command;
  const stage = snapshot?.stage ?? null;
  const complete = useCallback(async (): Promise<void> => {
    if (stage !== null) await run(stage);
  }, [run, stage]);
  return { complete, pending: command.pending, message: command.message };
}
