import { FEATURE } from '@/constants/features';
import type { ApiProblem } from '@/services/httpClient';
import type { TraceQuery } from '@/services/modelService';
import type { DecisionTraceResponse } from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/** Result of `useDecisionTrace`. */
export interface UseDecisionTraceResult {
  trace: DecisionTraceResponse | null;
  loading: boolean;
  error: ApiProblem | null;
}

/**
 * The forward pass of one decision ("show the math").
 *
 * @param query - what to trace; null while nothing is chosen
 * @returns the trace and its request state
 * @throws Error not implemented in the skeleton: feature/13-player-app
 */
export function useDecisionTrace(query: TraceQuery | null): UseDecisionTraceResult {
  return notImplemented(FEATURE.PLAYER_APP, query);
}
