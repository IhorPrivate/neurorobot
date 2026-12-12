import { useEffect, useState } from 'react';

import { usePlayerContext } from '@/context/PlayerContext';
import { usePlayerCommand } from '@/hooks/usePlayerCommand';
import { listModelVersions, rollbackModel } from '@/services/modelService';
import type { ModelCommandResponse, ModelVersionSummaryDto } from '@/types';

/** Result of `useModelHistory`. */
export interface UseModelHistoryResult {
  versions: ModelVersionSummaryDto[];
  rollback: (modelId: string) => Promise<void>;
  loading: boolean;
  pending: boolean;
  /** Pupil text of the last refused or failed rollback; null when there is none. */
  message: string | null;
}

interface Loaded {
  version: number;
  versions: ModelVersionSummaryDto[];
}

const NONE: ModelVersionSummaryDto[] = [];

/**
 * Version history of the own model and rollback. The list is requested again whenever the
 * participant's state version changes.
 *
 * @returns the versions, `rollback` and the request states
 */
export function useModelHistory(): UseModelHistoryResult {
  const { snapshot, dispatch } = usePlayerContext();
  const version = snapshot?.version ?? null;
  const [loaded, setLoaded] = useState<Loaded | null>(null);

  useEffect(() => {
    if (version === null) return;
    let cancelled = false;
    listModelVersions().then(
      (response) => {
        if (!cancelled) setLoaded({ version, versions: response.items });
      },
      () => {
        if (!cancelled) setLoaded((prev) => ({ version, versions: prev?.versions ?? NONE }));
      },
    );
    return () => {
      cancelled = true;
    };
  }, [version]);

  const command = usePlayerCommand<string, ModelCommandResponse>({
    send: (modelId, envelope) => rollbackModel({ ...envelope, modelId }),
    stateVersionOf: (response) => response.stateVersion,
    onSuccess: (response) => {
      dispatch({ type: 'state/patched', stateVersion: response.stateVersion, patch: { currentModel: response.model } });
    },
  });

  return {
    versions: loaded?.versions ?? NONE,
    rollback: async (modelId) => {
      await command.run(modelId);
    },
    loading: version !== null && loaded?.version !== version,
    pending: command.pending,
    message: command.message,
  };
}
