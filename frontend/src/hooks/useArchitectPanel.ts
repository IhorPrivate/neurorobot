import { useState } from 'react';

import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import { usePlayerContext } from '@/context/PlayerContext';
import { useArchitectureEditor } from '@/hooks/useArchitectureEditor';
import { useControlLock } from '@/hooks/useControlLock';
import { usePlayerPermissions } from '@/hooks/usePlayerPermissions';
import { useStaticCheck, type UseStaticCheckResult } from '@/hooks/useStaticCheck';
import type { DecisionTraceResponse, ModelArchitecture, ModelParameters } from '@/types';
import { type ArchitectureChoice, architectureChoices, architectureKey } from '@/utils/architectureView';
import { disabledReason } from '@/utils/playerGuards';

/** The read-only network drawing. */
export interface ArchitectGraphView {
  architecture: ModelArchitecture;
  parameters: ModelParameters;
  title: string;
  /** The decision of the last static check, drawn on the network (R1-18). */
  trace: DecisionTraceResponse | null;
}

/** View model of `ArchitectureChooser`. */
export interface ArchitectureChooserView {
  choices: Array<ArchitectureChoice & { checked: boolean }>;
  /** Radios and the button are locked (paused, offline, no permission); the reason is on the button. */
  disabled: boolean;
  onPick: (key: string) => void;
  onApply: () => void;
  pending: boolean;
  disabledReason: string | null;
  message: string | null;
}

/** View model of `ArchitectPanel`. */
export interface ArchitectPanelView {
  graph: ArchitectGraphView | null;
  chooser: ArchitectureChooserView;
  staticCheck: UseStaticCheckResult;
}

/**
 * Use case of level 1: the current network and the choice of its architecture.
 *
 * @returns the view model of the panel
 */
export function useArchitectPanel(): ArchitectPanelView {
  const { snapshot } = usePlayerContext();
  const editor = useArchitectureEditor();
  const lock = useControlLock();
  const permissions = usePlayerPermissions();
  const [picked, setPicked] = useState<string | null>(null);
  const staticCheck = useStaticCheck();

  const currentKey = architectureKey(editor.current);
  const selectedKey = picked ?? currentKey;
  const reason = disabledReason(lock, permissions.canEditArchitecture);
  const choices = architectureChoices(editor.options, editor.current).map((choice) => ({
    ...choice,
    checked: choice.key === selectedKey,
  }));
  const selected = choices.find((choice) => choice.checked);

  return {
    graph:
      snapshot === null
        ? null
        : {
            architecture: snapshot.currentModel.architecture,
            parameters: snapshot.currentModel.parameters,
            title: T.ARCHITECT.GRAPH_TITLE,
            trace: staticCheck.trace,
          },
    chooser: {
      choices,
      disabled: reason !== null,
      onPick: setPicked,
      onApply: () => {
        if (selected === undefined) return;
        void editor.apply(selected.sizes).then(() => {
          setPicked(null);
        });
      },
      pending: editor.pending,
      disabledReason: reason ?? (selected === undefined ? T.ARCHITECT.CHOOSE : null),
      message: editor.message,
    },
    staticCheck,
  };
}
