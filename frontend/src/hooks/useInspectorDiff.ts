import { useEffect, useState } from 'react';

import { useAdminContext } from '@/context/AdminContext';
import { useAdminScope } from '@/context/AdminScopeContext';
import { inspectorProblem } from '@/hooks/useParticipantInspector';
import { type ApiProblem, isApiProblem } from '@/services/httpClient';
import { inspectModelDiff } from '@/services/inspectorService';
import type { ModelDiffResponse } from '@/types';

/** Result of `useInspectorDiff`. */
export interface UseInspectorDiffResult {
  diff: ModelDiffResponse | null;
  loading: boolean;
  error: ApiProblem | null;
}

interface DiffAnswer {
  /** Participant the answer belongs to. */
  scope: string;
  /** Request the answer belongs to. */
  key: string;
  diff: ModelDiffResponse | null;
  error: ApiProblem | null;
}

/**
 * Weight changes of a participant's current model against one version, or against its parent.
 * Reloaded when the participant's model changes or the dashboard is loaded again.
 *
 * @param sessionId - id of the session; empty means idle
 * @param participantId - id of the participant
 * @param fromModelId - the version to compare with, or null for the parent of the current model
 */
export function useInspectorDiff(sessionId: string, participantId: string, fromModelId: string | null): UseInspectorDiffResult {
  const { subscribe } = useAdminScope();
  const { dispatch: dispatchAdmin } = useAdminContext();
  const [reloads, setReloads] = useState(0);
  const [answer, setAnswer] = useState<DiffAnswer | null>(null);
  const scope = `${sessionId}/${participantId}`;
  const key = `${scope}/${fromModelId ?? ''}/${String(reloads)}`;

  useEffect(
    () =>
      subscribe((signal) => {
        const wanted =
          signal.kind === 'loaded' ||
          (signal.kind === 'event' && signal.event.type === 'model.updated' && signal.event.data.participantId === participantId);
        if (wanted) setReloads((count) => count + 1);
      }),
    [subscribe, participantId],
  );

  useEffect(() => {
    if (sessionId === '') return undefined;
    let current = true;
    inspectModelDiff(sessionId, participantId, fromModelId === null ? undefined : { from: fromModelId }).then(
      (diff) => {
        if (current) setAnswer({ scope, key, diff, error: null });
      },
      (error: unknown) => {
        if (!current) return;
        if (isApiProblem(error) && error.status === 401) dispatchAdmin({ type: 'me/loaded', admin: null });
        setAnswer({ scope, key, diff: null, error: inspectorProblem(error) });
      },
    );
    return () => {
      current = false;
    };
  }, [sessionId, participantId, fromModelId, scope, key, dispatchAdmin]);

  const fresh = answer !== null && answer.scope === scope ? answer : null;
  return {
    diff: fresh?.diff ?? null,
    loading: sessionId !== '' && fresh?.key !== key,
    error: fresh?.key === key ? fresh.error : null,
  };
}
