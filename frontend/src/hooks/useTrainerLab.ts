import { useState } from 'react';

import { usePlayerContext } from '@/context/PlayerContext';
import { TRAINER_TEXTS } from '@/constants/trainerTexts';
import { useControlLock } from '@/hooks/useControlLock';
import { usePlayerPermissions } from '@/hooks/usePlayerPermissions';
import { useStaticCheck, type UseStaticCheckResult } from '@/hooks/useStaticCheck';
import { useWeightEditor } from '@/hooks/useWeightEditor';
import { useWorld } from '@/hooks/useWorld';
import type { ModelArchitecture, ModelParameters } from '@/types';
import type { WeightEditorProps, WeightTarget } from '@/types/network';
import { disabledReason } from '@/utils/playerGuards';
import { applyDraft, parameterKey, savedValue } from '@/utils/weightDraft';

/** Result of `useTrainerLab`: everything `WeightLab` draws. */
export interface UseTrainerLabResult {
  /** False until the model is loaded. */
  ready: boolean;
  architecture: ModelArchitecture | null;
  /** Saved parameters with the draft laid over them. */
  parameters: ModelParameters | null;
  /** The target shown as chosen in the graph; null while the sheet is closed. */
  selected: WeightTarget | null;
  onSelect: (target: WeightTarget) => void;
  sheetOpen: boolean;
  onCloseSheet: () => void;
  /** Props of `WeightEditor`; null while nothing is selected. */
  editor: WeightEditorProps | null;
  staticCheck: UseStaticCheckResult;
  /** Line about unsaved changes. */
  draftText: string;
  /** Why editing is off (pause, offline, stage); null when it is on. */
  lockReason: string | null;
  message: string | null;
}

/**
 * Use case of the weight lab: the editor with its draft, the static check's trace, the lock
 * and the bottom sheet.
 *
 * @returns the view model of `WeightLab`
 */
export function useTrainerLab(): UseTrainerLabResult {
  const editor = useWeightEditor();
  const staticCheck = useStaticCheck();
  const { snapshot } = usePlayerContext();
  const { world, level } = useWorld();
  const lock = useControlLock();
  const permissions = usePlayerPermissions();
  const [sheetOpen, setSheetOpen] = useState(false);

  const stageLevel = snapshot === null ? null : level(snapshot.stage);
  const notEditable = stageLevel !== null && !stageLevel.weightsEditable ? TRAINER_TEXTS.LAB.NOT_EDITABLE : null;
  const lockReason = notEditable ?? disabledReason(lock, permissions.canEditWeights);

  const { model, selected, draft } = editor;
  const target = sheetOpen ? selected : null;
  let props: WeightEditorProps | null = null;
  if (model !== null && target !== null && world !== null) {
    const saved = savedValue(model.parameters, target) ?? 0;
    props = {
      architecture: model.architecture,
      target,
      savedValue: saved,
      value: draft.get(parameterKey(target)) ?? saved,
      step: world.weightStep,
      trace: staticCheck.trace,
      dirty: editor.dirty,
      pending: editor.pending,
      disabledReason: lockReason,
      error: editor.message,
      onChange: editor.setValue,
      onCommit: () => {
        void editor.commit();
      },
      onDiscard: editor.discard,
    };
  }

  return {
    ready: model !== null,
    architecture: model?.architecture ?? null,
    parameters: model === null ? null : applyDraft(model.parameters, draft),
    selected: target,
    onSelect: (next) => {
      editor.select(next);
      setSheetOpen(true);
    },
    sheetOpen: props !== null,
    onCloseSheet: () => {
      setSheetOpen(false);
    },
    editor: props,
    staticCheck,
    draftText: editor.dirty ? TRAINER_TEXTS.LAB.DRAFT(draft.size) : TRAINER_TEXTS.LAB.NO_DRAFT,
    lockReason,
    message: editor.message,
  };
}
