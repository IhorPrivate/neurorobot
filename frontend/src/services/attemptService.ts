import type {
  AttemptListResponse,
  AttemptReplay,
  StartAttemptRequest,
  StartAttemptResponse,
} from '@/types';
import { ensureCsrf, http } from '@/services/httpClient';

/*
 * Module `attempts`: scored runs of the participant and their replays.
 * Signatures are frozen (docs/architecture.md f.1). Every function returns the response body; a non-2xx answer rejects with
 * `ApiProblem`. Mutations await `ensureCsrf()` first. Paths are relative to /api/v1.
 */

/**
 * `POST /player/attempts` (operation `startAttempt`).
 * Starts a scored run with the current model frozen. The server runs it tick by tick.
 *
 * @param body - complete command with `commandId` and `expectedStateVersion`
 */
export async function startAttempt(body: StartAttemptRequest): Promise<StartAttemptResponse> {
  await ensureCsrf();
  return (await http.post<StartAttemptResponse>('/player/attempts', body)).data;
}

/**
 * `GET /player/attempts` (operation `listAttempts`).
 * The participant's own scored attempts, by stage and attempt number.
 *
 * @param stage - one stage, 1 to 5; every stage when omitted
 */
export function listAttempts(stage?: number): Promise<AttemptListResponse> {
  return http.get<AttemptListResponse>('/player/attempts', { params: { stage } }).then((r) => r.data);
}

/**
 * `GET /player/attempts/{attemptId}/replay` (operation `getAttemptReplay`).
 * Every recorded step of one own attempt, with the frozen model and the scene.
 *
 * @param attemptId - id of the attempt
 */
export function getAttemptReplay(attemptId: string): Promise<AttemptReplay> {
  return http.get<AttemptReplay>(`/player/attempts/${encodeURIComponent(attemptId)}/replay`).then((r) => r.data);
}
