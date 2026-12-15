import { useEffect, useState } from 'react';

import { type ApiProblem, isApiProblem } from '@/services/httpClient';
import { getDecisionTrace, type TraceQuery } from '@/services/modelService';
import type { DecisionTraceResponse } from '@/types';

/** Result of `useDecisionTrace`. */
export interface UseDecisionTraceResult {
  trace: DecisionTraceResponse | null;
  loading: boolean;
  error: ApiProblem | null;
}

interface Settled {
  key: string;
  trace: DecisionTraceResponse | null;
  error: ApiProblem | null;
}

/**
 * The forward pass of one decision ("show the math"). Fetches when the JSON of the query changes.
 *
 * @param query - what to trace; null while nothing is chosen
 * @returns the trace and its request state; `error` is null for a network error too (no trace, not loading)
 */
export function useDecisionTrace(query: TraceQuery | null): UseDecisionTraceResult {
  const key = query === null ? null : JSON.stringify(query);
  const [settled, setSettled] = useState<Settled | null>(null);

  useEffect(() => {
    if (key === null) return;
    let cancelled = false;
    const parsed = JSON.parse(key) as TraceQuery; // our own serialisation of `query` above
    getDecisionTrace(parsed).then(
      (trace) => {
        if (!cancelled) setSettled({ key, trace, error: null });
      },
      (caught: unknown) => {
        if (!cancelled) setSettled({ key, trace: null, error: isApiProblem(caught) ? caught : null });
      },
    );
    return () => {
      cancelled = true;
    };
  }, [key]);

  if (key === null || settled?.key !== key) return { trace: null, loading: key !== null, error: null };
  return { trace: settled.trace, loading: false, error: settled.error };
}
