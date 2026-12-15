import { useCallback } from 'react';

import { usePlayerContext } from '@/context/PlayerContext';
import { usePlayerCommand } from '@/hooks/usePlayerCommand';
import { setReady as sendReady } from '@/services/participantService';

/** Result of `useReady`. */
export interface UseReadyResult {
  ready: boolean;
  setReady: (ready: boolean) => Promise<void>;
  pending: boolean;
  /** Text for the pupil when the last command was refused or failed. */
  message: string | null;
}

/**
 * Readiness toggle of the lobby.
 *
 * @returns the current flag, the command and its pending state
 */
export function useReady(): UseReadyResult {
  const { snapshot, dispatch } = usePlayerContext();
  const command = usePlayerCommand({
    send: (ready: boolean, envelope) => sendReady({ ...envelope, ready }),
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
  const setReady = useCallback(
    async (ready: boolean): Promise<void> => {
      await run(ready);
    },
    [run],
  );
  return { ready: snapshot?.participant.status === 'READY', setReady, pending: command.pending, message: command.message };
}
