import { useState } from 'react';

import { usePlayerContext } from '@/context/PlayerContext';
import { usePlayerCommand } from '@/hooks/usePlayerCommand';
import type { ApiProblem } from '@/services/httpClient';
import { patchWeights } from '@/services/modelService';
import type { ModelCommandResponse, ModelDto } from '@/types';
import type { WeightTarget } from '@/types/network';
import { buildPatch, isValidTarget, setDraftValue, type WeightsPatch } from '@/utils/weightDraft';

/** One parameter the editor can select: a connection or a neuron's bias (05's `WeightTarget`). */
export type EditableParameter = WeightTarget;

/** Result of `useWeightEditor`. */
export interface UseWeightEditorResult {
  model: ModelDto | null;
  /** Values changed but not committed yet, keyed by parameter. */
  draft: Map<string, number>;
  select: (edge: EditableParameter) => void;
  selected: EditableParameter | null;
  /** Sets the draft value of the selected parameter, -1..1. */
  setValue: (value: number) => void;
  /** Sends the draft as one weights patch. */
  commit: () => Promise<void>;
  discard: () => void;
  dirty: boolean;
  pending: boolean;
  error: ApiProblem | null;
  /** Pupil text of the last refused or failed commit; null when there is none. */
  message: string | null;
}

interface DraftStore {
  modelId: string | null;
  draft: Map<string, number>;
}

const EMPTY_DRAFT = new Map<string, number>();
const EMPTY_STORE: DraftStore = { modelId: null, draft: EMPTY_DRAFT };

/**
 * Manual editing of weights and biases with a local draft. The draft belongs to one model
 * version: it survives pause and selection changes, and is dropped when the current model changes.
 *
 * @returns the model, the draft, the selection and the commit state
 */
export function useWeightEditor(): UseWeightEditorResult {
  const { snapshot, dispatch } = usePlayerContext();
  const model = snapshot?.currentModel ?? null;
  const [store, setStore] = useState<DraftStore>(EMPTY_STORE);
  const [picked, setPicked] = useState<EditableParameter | null>(null);

  const draft = model !== null && store.modelId === model.id ? store.draft : EMPTY_DRAFT;
  const selected = model !== null && picked !== null && isValidTarget(model.parameters, picked) ? picked : null;

  const command = usePlayerCommand<WeightsPatch, ModelCommandResponse>({
    send: (patch, envelope) => patchWeights({ ...envelope, changes: patch.changes, biasChanges: patch.biasChanges }),
    stateVersionOf: (response) => response.stateVersion,
    onSuccess: (response) => {
      dispatch({ type: 'state/patched', stateVersion: response.stateVersion, patch: { currentModel: response.model } });
      setStore(EMPTY_STORE);
    },
  });

  return {
    model,
    draft,
    select: setPicked,
    selected,
    setValue: (value) => {
      if (model === null || selected === null) return;
      setStore((prev) => {
        const base = prev.modelId === model.id ? prev.draft : EMPTY_DRAFT;
        return { modelId: model.id, draft: setDraftValue(base, model.parameters, selected, value) };
      });
    },
    commit: async () => {
      if (draft.size === 0) return;
      await command.run(buildPatch(draft));
    },
    discard: () => {
      setStore(EMPTY_STORE);
      command.clear();
    },
    dirty: draft.size > 0,
    pending: command.pending,
    error: command.error,
    message: command.message,
  };
}
