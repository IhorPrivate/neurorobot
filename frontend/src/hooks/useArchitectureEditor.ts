import { usePlayerCommand } from '@/hooks/usePlayerCommand';
import { usePlayerContext } from '@/context/PlayerContext';
import { useWorld } from '@/hooks/useWorld';
import { changeArchitecture } from '@/services/modelService';
import type { ApiProblem } from '@/services/httpClient';
import type { ArchitectureOptionDto, ModelCommandResponse } from '@/types';
import { hiddenSizesOf } from '@/utils/architectureView';

/** Result of `useArchitectureEditor`. */
export interface UseArchitectureEditorResult {
  /** Architectures the level allows. */
  options: ArchitectureOptionDto[];
  /** Hidden layer sizes of the current model. */
  current: number[];
  apply: (hiddenLayerSizes: number[]) => Promise<void>;
  pending: boolean;
  error: ApiProblem | null;
  /** Pupil text of the last refusal or failure; null when there is none. */
  message: string | null;
}

const NO_OPTIONS: ArchitectureOptionDto[] = [];

/**
 * Choice of the hidden layers of the model; a success replaces `currentModel` of the snapshot.
 *
 * @returns the options, the current choice, `apply` and its request state
 */
export function useArchitectureEditor(): UseArchitectureEditorResult {
  const { snapshot, dispatch } = usePlayerContext();
  const world = useWorld();
  const command = usePlayerCommand<number[], ModelCommandResponse>({
    send: (hiddenLayerSizes, envelope) => changeArchitecture({ ...envelope, hiddenLayerSizes }),
    stateVersionOf: (response) => response.stateVersion,
    onSuccess: (response) => {
      dispatch({ type: 'state/patched', stateVersion: response.stateVersion, patch: { currentModel: response.model } });
    },
  });
  const { run } = command;
  return {
    options: world.level(1)?.allowedArchitectures ?? NO_OPTIONS,
    current: snapshot === null ? [] : hiddenSizesOf(snapshot.currentModel.architecture),
    apply: async (hiddenLayerSizes) => {
      await run(hiddenLayerSizes);
    },
    pending: command.pending,
    error: command.error,
    message: command.message,
  };
}
