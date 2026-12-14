import { act, renderHook } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { useBoardPager } from './useBoardPager';

beforeEach(() => {
  vi.useFakeTimers({ shouldAdvanceTime: true });
});
afterEach(() => {
  vi.useRealTimers();
});

const tick = (ms: number) => act(() => vi.advanceTimersByTimeAsync(ms));

describe('useBoardPager', () => {
  // Red when the page number is not wrapped (page + 1 unbounded) or pageSize is ignored.
  it('T22 turns pages every 10 s and wraps; one page has no timer; shrinking clamps the page', async () => {
    const { result, rerender } = renderHook(({ rows }) => useBoardPager(rows), { initialProps: { rows: 25 } });
    expect(result.current).toEqual({ page: 0, pageCount: 3 });
    await tick(10_000);
    expect(result.current.page).toBe(1);
    await tick(10_000);
    expect(result.current.page).toBe(2);
    rerender({ rows: 8 });
    expect(result.current).toEqual({ page: 0, pageCount: 1 });

    const wrapping = renderHook(() => useBoardPager(25));
    await tick(30_000);
    expect(wrapping.result.current.page).toBe(0);

    const single = renderHook(() => useBoardPager(8));
    await tick(60_000);
    expect(single.result.current).toEqual({ page: 0, pageCount: 1 });
    expect(vi.getTimerCount()).toBe(1);

    const small = renderHook(({ size }) => useBoardPager(20, size), { initialProps: { size: 5 } });
    expect(small.result.current).toEqual({ page: 0, pageCount: 4 });
    await tick(30_000);
    expect(small.result.current.page).toBe(3);
    await tick(10_000);
    expect(small.result.current.page).toBe(0);

    const phase = renderHook(({ size }) => useBoardPager(20, size), { initialProps: { size: 10 } });
    await tick(10_000);
    expect(phase.result.current).toEqual({ page: 1, pageCount: 2 });
    phase.rerender({ size: 5 });
    expect(phase.result.current).toEqual({ page: 1, pageCount: 4 });
  });
});
