import { useEffect, useState } from 'react';

import { getTrainingJob } from '@/services/trainingService';
import { type CurvePoint, curveFromEpisodes } from '@/utils/trainingView';

/** Result of `useTrainingCurve`. */
export interface UseTrainingCurveResult {
  /** Points of the reward chart; null while loading, after a failed read or without a job. */
  points: CurvePoint[] | null;
  loading: boolean;
}

interface Loaded {
  jobId: string;
  points: CurvePoint[] | null;
}

/**
 * The reward curve of a finished training job, read once from `GET /player/train/{jobId}`
 * `episodes` (specification 10.5; note of 11: the events of a short job carry almost no curve).
 *
 * @param jobId - the finished job; null reads nothing
 * @returns the chart points and the request state
 */
export function useTrainingCurve(jobId: string | null): UseTrainingCurveResult {
  const [loaded, setLoaded] = useState<Loaded | null>(null);

  useEffect(() => {
    if (jobId === null) return;
    let cancelled = false;
    getTrainingJob(jobId).then(
      (job) => {
        const points = curveFromEpisodes(job.episodes ?? []);
        if (!cancelled) setLoaded({ jobId, points: points.length === 0 ? null : points });
      },
      () => {
        if (!cancelled) setLoaded({ jobId, points: null });
      },
    );
    return () => {
      cancelled = true;
    };
  }, [jobId]);

  if (jobId === null) return { points: null, loading: false };
  const current = loaded?.jobId === jobId ? loaded : null;
  return { points: current?.points ?? null, loading: current === null };
}
