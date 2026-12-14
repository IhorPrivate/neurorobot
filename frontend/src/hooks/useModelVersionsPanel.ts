import { useState } from 'react';

import { MODEL_ORIGIN_TEXTS } from '@/constants/playerTexts';
import { TRAINER_TEXTS } from '@/constants/trainerTexts';
import { usePlayerContext } from '@/context/PlayerContext';
import { useControlLock } from '@/hooks/useControlLock';
import { useModelDiff } from '@/hooks/useModelDiff';
import { useModelHistory } from '@/hooks/useModelHistory';
import { usePlayerPermissions } from '@/hooks/usePlayerPermissions';
import type { ModelArchitecture, ModelDiffResponse, ModelParameters } from '@/types';
import { disabledReason } from '@/utils/playerGuards';
import { diffSummaryText } from '@/utils/trainingView';

/** One version of the list. */
export interface VersionRowView {
  id: string;
  title: string;
  originText: string;
  detailText: string;
  current: boolean;
  comparing: boolean;
  /** Why rollback is off (current version, pause, stage); null when it works. */
  rollbackReason: string | null;
  onRollback: () => void;
  onCompare: () => void;
}

/** What the open comparison shows. */
export interface VersionCompareView {
  loading: boolean;
  errorText: string | null;
  diff: ModelDiffResponse | null;
  summaryText: string | null;
  /** Graph of the current model; null when it cannot be drawn. */
  graph: { architecture: ModelArchitecture; parameters: ModelParameters } | null;
}

/** Result of `useModelVersionsPanel`. */
export interface UseModelVersionsPanelResult {
  rows: VersionRowView[];
  loading: boolean;
  pending: boolean;
  message: string | null;
  compare: VersionCompareView | null;
}

/**
 * Use case of the version list: history, free rollback and compare-with-current.
 *
 * @returns the view model of `ModelVersionList`
 */
export function useModelVersionsPanel(): UseModelVersionsPanelResult {
  const history = useModelHistory();
  const { snapshot } = usePlayerContext();
  const lock = useControlLock();
  const permissions = usePlayerPermissions();
  const [compareId, setCompareId] = useState<string | null>(null);
  const diff = useModelDiff(compareId ?? undefined, undefined, compareId !== null);

  // Rollback is an architecture change in the state machine (architecture d.2, R1-10).
  const gate = disabledReason(lock, permissions.canEditArchitecture);
  const rows: VersionRowView[] = history.versions.map((v) => ({
    id: v.id,
    title: TRAINER_TEXTS.VERSIONS.REVISION(v.revision),
    originText: MODEL_ORIGIN_TEXTS[v.origin],
    detailText: `${TRAINER_TEXTS.VERSIONS.HIDDEN(v.hiddenLayerSizes)}, ${TRAINER_TEXTS.VERSIONS.INPUTS(v.observationKeys.length)}`,
    current: v.current,
    comparing: v.id === compareId,
    rollbackReason: v.current ? TRAINER_TEXTS.VERSIONS.CURRENT : gate,
    onRollback: () => {
      void history.rollback(v.id);
    },
    onCompare: () => {
      setCompareId((prev) => (prev === v.id ? null : v.id));
    },
  }));

  const current = snapshot?.currentModel ?? null;
  let compare: VersionCompareView | null = null;
  if (compareId !== null) {
    compare = {
      loading: diff.loading,
      errorText: diff.error === null ? null : TRAINER_TEXTS.VERSIONS.DIFF_ERROR,
      diff: diff.diff,
      summaryText: diff.diff === null ? null : diffSummaryText(diff.diff),
      graph:
        current !== null && diff.diff?.toModelId === current.id
          ? { architecture: current.architecture, parameters: current.parameters }
          : null,
    };
  }

  return { rows, loading: history.loading, pending: history.pending, message: history.message, compare };
}
