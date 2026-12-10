import { FEATURE } from '@/constants/features';
import type { ApiProblem } from '@/services/httpClient';
import type { ModelDto } from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/** One parameter the editor can select: a connection or a neuron's bias. */
export type EditableParameter =
  | { kind: 'weight'; layer: number; from: number; to: number }
  | { kind: 'bias'; layer: number; index: number };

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
}

/**
 * Manual editing of weights and biases with a local draft.
 *
 * @returns the model, the draft, the selection and the commit state
 * @throws Error not implemented in the skeleton: feature/13-player-app
 */
export function useWeightEditor(): UseWeightEditorResult {
  return notImplemented(FEATURE.PLAYER_APP);
}
