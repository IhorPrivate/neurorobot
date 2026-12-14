import { renderHook, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';

import { getTrainingJob } from '@/services/trainingService';
import { aTrainingJob } from '@/test/playerBuilders';
import type { TrainingJobDto } from '@/types';

import { useTrainingCurve } from './useTrainingCurve';

vi.mock('@/services/trainingService');

const episodes = (n: number): NonNullable<TrainingJobDto['episodes']> =>
  Array.from({ length: n }, (_v, i) => ({ episodeNo: i + 1, totalReward: i, steps: 5, success: true }));

describe('useTrainingCurve', () => {
  // Red when the answer of an old id is kept under a new id, or a null id still reads or shows loading.
  it('T147 useTrainingCurve: null id reads nothing; no or empty episodes and a failed read give no points; an answer after unmount or id change is dropped', async () => {
    const idle = renderHook(() => useTrainingCurve(null));
    expect(idle.result.current).toEqual({ points: null, loading: false });
    expect(getTrainingJob).not.toHaveBeenCalled();

    vi.mocked(getTrainingJob).mockResolvedValueOnce(aTrainingJob());
    const none = renderHook(() => useTrainingCurve('j0'));
    expect(none.result.current.loading).toBe(true);
    await waitFor(() => {
      expect(none.result.current).toEqual({ points: null, loading: false });
    });

    vi.mocked(getTrainingJob).mockResolvedValueOnce({ ...aTrainingJob(), episodes: [] });
    const empty = renderHook(() => useTrainingCurve('j1'));
    await waitFor(() => {
      expect(empty.result.current.loading).toBe(false);
    });
    expect(empty.result.current.points).toBeNull();

    vi.mocked(getTrainingJob).mockRejectedValueOnce(new Error('offline'));
    const failed = renderHook(() => useTrainingCurve('j2'));
    await waitFor(() => {
      expect(failed.result.current.loading).toBe(false);
    });
    expect(failed.result.current.points).toBeNull();

    // The first answer comes late, after the id changed: only the second is shown.
    let late: (job: TrainingJobDto) => void = () => undefined;
    vi.mocked(getTrainingJob).mockImplementationOnce(() => new Promise<TrainingJobDto>((resolve) => { late = resolve; }));
    vi.mocked(getTrainingJob).mockResolvedValueOnce({ ...aTrainingJob(), episodes: episodes(10) });
    const switching = renderHook(({ id }) => useTrainingCurve(id), { initialProps: { id: 'a' } });
    switching.rerender({ id: 'b' });
    await waitFor(() => {
      expect(switching.result.current.points).toHaveLength(1);
    });
    late({ ...aTrainingJob(), episodes: episodes(20) });
    await Promise.resolve();
    expect(switching.result.current.points).toHaveLength(1);

    // The curve of the old id is never shown under a new id while it loads.
    vi.mocked(getTrainingJob).mockResolvedValueOnce({ ...aTrainingJob(), episodes: episodes(10) });
    vi.mocked(getTrainingJob).mockImplementationOnce(() => new Promise<TrainingJobDto>(() => undefined));
    const next = renderHook(({ id }) => useTrainingCurve(id), { initialProps: { id: 'c' } });
    await waitFor(() => {
      expect(next.result.current.points).toHaveLength(1);
    });
    next.rerender({ id: 'd' });
    expect(next.result.current).toEqual({ points: null, loading: true });

    // An answer after unmount sets nothing (no React warning).
    const error = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    let afterUnmount: (job: TrainingJobDto) => void = () => undefined;
    vi.mocked(getTrainingJob).mockImplementationOnce(() => new Promise<TrainingJobDto>((resolve) => { afterUnmount = resolve; }));
    renderHook(() => useTrainingCurve('z')).unmount();
    afterUnmount({ ...aTrainingJob(), episodes: episodes(10) });
    await Promise.resolve();
    expect(error).not.toHaveBeenCalled();
  });
});
