import { renderHook, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';

import { getDecisionTrace, type TraceQuery } from '@/services/modelService';
import { aProblem } from '@/test/playerBuilders';
import { aTrace, anArchitecture } from '@/test/uiKitBuilders';

import { useDecisionTrace } from './useDecisionTrace';

vi.mock('@/services/modelService');

describe('useDecisionTrace', () => {
  // Red when the effect depends on the query object: a new object with the same JSON would fetch the trace again.
  it('T31 fetches nothing for a null query; an equal query (a new object, the same JSON) does not refetch; an error gives the problem', async () => {
    const trace = aTrace(anArchitecture([4, 3]));
    vi.mocked(getDecisionTrace).mockResolvedValue(trace);
    const { result, rerender } = renderHook(({ query }: { query: TraceQuery | null }) => useDecisionTrace(query), {
      initialProps: { query: null as TraceQuery | null },
    });
    expect(result.current).toEqual({ trace: null, loading: false, error: null });
    expect(getDecisionTrace).not.toHaveBeenCalled();

    rerender({ query: { observation: [1, 0, 1, 0] } });
    expect(result.current.loading).toBe(true);
    await waitFor(() => {
      expect(result.current.trace).toBe(trace);
    });
    expect(result.current.loading).toBe(false);

    rerender({ query: { observation: [1, 0, 1, 0] } });
    expect(result.current.trace).toBe(trace);
    expect(getDecisionTrace).toHaveBeenCalledTimes(1);

    const problem = aProblem(404, 'ATTEMPT_NOT_FOUND');
    vi.mocked(getDecisionTrace).mockRejectedValue(problem);
    rerender({ query: { attemptId: 'a1', stepNo: 3 } });
    await waitFor(() => {
      expect(result.current.error).toBe(problem);
    });
    expect(result.current.trace).toBeNull();
    expect(getDecisionTrace).toHaveBeenCalledTimes(2);
    expect(getDecisionTrace).toHaveBeenLastCalledWith({ attemptId: 'a1', stepNo: 3 });
  });
});
