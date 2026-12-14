import { renderHook, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';

import { listWorlds } from '@/services/worldService';
import { aWorldSummary } from '@/test/adminBuilders';
import { deferred } from '@/test/renderAdmin';

import { useWorlds } from './useWorlds';

vi.mock('@/services/worldService', () => ({ listWorlds: vi.fn() }));

describe('useWorlds', () => {
  // Red when `loading` is never cleared.
  it('T22 returns the worlds and clears loading; a failed load leaves the list empty and sets failed', async () => {
    vi.mocked(listWorlds).mockResolvedValueOnce({ items: [aWorldSummary()] });
    const { result } = renderHook(() => useWorlds());
    expect(result.current.loading).toBe(true);
    await waitFor(() => { expect(result.current.loading).toBe(false); });
    expect(result.current.worlds).toHaveLength(1);

    vi.mocked(listWorlds).mockRejectedValueOnce(new Error('x'));
    const failed = renderHook(() => useWorlds());
    await waitFor(() => { expect(failed.result.current.loading).toBe(false); });
    expect(failed.result.current.worlds).toEqual([]);
    expect(failed.result.current.failed).toBe(true);
    expect(result.current.failed).toBe(false);
  });

  // Red when `failed` is never set, or is set on success too.
  it('FT-6 a rejected load gives failed true and no worlds; a resolved one gives failed false', async () => {
    vi.mocked(listWorlds).mockRejectedValueOnce(new Error('x'));
    const bad = renderHook(() => useWorlds());
    expect(bad.result.current.failed).toBe(false);
    await waitFor(() => { expect(bad.result.current.loading).toBe(false); });
    expect(bad.result.current).toEqual({ worlds: [], loading: false, failed: true });

    vi.mocked(listWorlds).mockResolvedValueOnce({ items: [aWorldSummary()] });
    const good = renderHook(() => useWorlds());
    await waitFor(() => { expect(good.result.current.loading).toBe(false); });
    expect(good.result.current.failed).toBe(false);
    expect(good.result.current.worlds).toHaveLength(1);
  });

  it('T22b ignores an answer after unmount', async () => {
    const answer = deferred<{ items: never[] }>();
    vi.mocked(listWorlds).mockReturnValueOnce(answer.promise);
    const { result, unmount } = renderHook(() => useWorlds());
    unmount();
    answer.resolve({ items: [] });
    await Promise.resolve();
    expect(result.current.loading).toBe(true);

    const failing = deferred<never>();
    vi.mocked(listWorlds).mockReturnValueOnce(failing.promise);
    const second = renderHook(() => useWorlds());
    second.unmount();
    failing.reject(new Error('x'));
    await Promise.resolve();
    expect(second.result.current.loading).toBe(true);
  });
});
