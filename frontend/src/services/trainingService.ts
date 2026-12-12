import type { TrainRequest, TrainResponse, TrainingJobDto } from '@/types';
import { ensureCsrf, http } from '@/services/httpClient';

/*
 * Module `training`: paid training jobs of the participant.
 * Signatures are frozen (docs/architecture.md f.1). Every function returns the response body; a non-2xx answer rejects with
 * `ApiProblem`. Mutations await `ensureCsrf()` first. Paths are relative to /api/v1.
 */

/**
 * `POST /player/train` (operation `startTraining`).
 * Buys a training pack and queues the job. Progress arrives as events; the result is a new model version.
 *
 * @param body - complete command with `commandId` and `expectedStateVersion`
 */
export async function startTraining(body: TrainRequest): Promise<TrainResponse> {
  await ensureCsrf();
  return (await http.post<TrainResponse>('/player/train', body)).data;
}

/**
 * `GET /player/train/{jobId}` (operation `getTrainingJob`).
 * Status, progress and per-episode summaries of one own training job.
 *
 * @param jobId - id of the job
 */
export function getTrainingJob(jobId: string): Promise<TrainingJobDto> {
  return http.get<TrainingJobDto>(`/player/train/${encodeURIComponent(jobId)}`).then((r) => r.data);
}
