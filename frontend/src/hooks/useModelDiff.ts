import { useEffect, useState } from 'react';

import { usePlayerContext } from '@/context/PlayerContext';
import { isApiProblem, type ApiProblem } from '@/services/httpClient';
import { getModelDiff } from '@/services/modelService';
import type { ModelDiffResponse } from '@/types';

/** Result of `useModelDiff`. */
export interface UseModelDiffResult {
  diff: ModelDiffResponse | null;
  loading: boolean;
  error: ApiProblem | null;
}

interface Loaded {
  key: string;
  diff: ModelDiffResponse | null;
  error: ApiProblem | null;
}

/**
 * Before and after between two own model versions.
 *
 * @param from - older version; the parent of `to` when omitted
 * @param to - newer version; the current model when omitted
 * @param enabled - false: nothing is requested (no job or version to compare); default true
 * @returns the difference and its request state
 */
export function useModelDiff(from?: string, to?: string, enabled = true): UseModelDiffResult {
  const { snapshot } = usePlayerContext();
  // A diff against the current model changes when the current model does.
  const currentId = to === undefined ? (snapshot?.currentModel.id ?? '') : '';
  const key = `${from ?? ''}|${to ?? ''}|${currentId}`;
  const [loaded, setLoaded] = useState<Loaded | null>(null);

  useEffect(() => {
    if (!enabled) return;
    let cancelled = false;
    const params: { from?: string; to?: string } = {};
    if (from !== undefined) params.from = from;
    if (to !== undefined) params.to = to;
    getModelDiff(params).then(
      (diff) => {
        if (!cancelled) setLoaded({ key, diff, error: null });
      },
      (reason: unknown) => {
        if (!cancelled) setLoaded({ key, diff: null, error: isApiProblem(reason) ? reason : null });
      },
    );
    return () => {
      cancelled = true;
    };
  }, [enabled, key, from, to]);

  const current = enabled && loaded?.key === key ? loaded : null;
  return { diff: current?.diff ?? null, loading: enabled && current === null, error: current?.error ?? null };
}
