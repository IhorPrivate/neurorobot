import { act, renderHook, waitFor } from '@testing-library/react';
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

  // Red when the `cancelled` checks are dropped: a late answer of the old query would replace the new one.
  it('T109a an answer or a failure that arrives after the query changed or after unmount is ignored', async () => {
    const answers: Array<{ ok: (t: ReturnType<typeof aTrace>) => void; fail: (e: Error) => void }> = [];
    vi.mocked(getDecisionTrace).mockImplementation(() => new Promise((ok, fail) => { answers.push({ ok, fail }); }));
    const { result, rerender, unmount } = renderHook(({ query }: { query: TraceQuery | null }) => useDecisionTrace(query), {
      initialProps: { query: { observation: [1, 0] } as TraceQuery | null },
    });
    rerender({ query: { observation: [0, 1] } });
    const fresh = aTrace(anArchitecture([2, 2]));

    await act(async () => {
      answers[1]?.ok(fresh);
      answers[0]?.ok(aTrace(anArchitecture([3, 3])));
      await Promise.resolve();
    });
    expect(result.current.trace).toBe(fresh);

    rerender({ query: { observation: [1, 1] } });
    rerender({ query: { observation: [0, 0] } });
    await act(async () => {
      answers[2]?.fail(new Error('late'));
      await Promise.resolve();
    });
    expect(result.current.loading).toBe(true);
    unmount();
    await act(async () => {
      answers[3]?.ok(fresh);
      await Promise.resolve();
    });
    expect(getDecisionTrace).toHaveBeenCalledTimes(4);
  });
});
