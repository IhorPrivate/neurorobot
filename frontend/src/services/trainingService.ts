import { FEATURE } from '@/constants/features';
import type { TrainRequest, TrainResponse, TrainingJobDto } from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/*
 * Module `training`: paid training jobs of the participant.
 * Stubs of the skeleton: signatures are frozen (docs/architecture.md f.1), bodies belong to
 * feature/13-player-app. Every function returns the response body; a non-2xx answer rejects with
 * `ApiProblem`. Mutations await `ensureCsrf()` first. Paths are relative to /api/v1.
 */

/**
 * `POST /player/train` (operation `startTraining`).
 * Buys a training pack and queues the job. Progress arrives as events; the result is a new model version.
 *
 * @param body - complete command with `commandId` and `expectedStateVersion`
 */
export function startTraining(body: TrainRequest): Promise<TrainResponse> {
  return notImplemented(FEATURE.PLAYER_APP, body);
}

/**
 * `GET /player/train/{jobId}` (operation `getTrainingJob`).
 * Status, progress and per-episode summaries of one own training job.
 *
 * @param jobId - id of the job
 */
export function getTrainingJob(jobId: string): Promise<TrainingJobDto> {
  return notImplemented(FEATURE.PLAYER_APP, jobId);
}
