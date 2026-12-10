import { FEATURE } from '@/constants/features';
import type {
  AttemptListResponse,
  AttemptReplay,
  StartAttemptRequest,
  StartAttemptResponse,
} from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/*
 * Module `attempts`: scored runs of the participant and their replays.
 * Stubs of the skeleton: signatures are frozen (docs/architecture.md f.1), bodies belong to
 * feature/13-player-app. Every function returns the response body; a non-2xx answer rejects with
 * `ApiProblem`. Mutations await `ensureCsrf()` first. Paths are relative to /api/v1.
 */

/**
 * `POST /player/attempts` (operation `startAttempt`).
 * Starts a scored run with the current model frozen. The server runs it tick by tick.
 *
 * @param body - complete command with `commandId` and `expectedStateVersion`
 */
export function startAttempt(body: StartAttemptRequest): Promise<StartAttemptResponse> {
  return notImplemented(FEATURE.PLAYER_APP, body);
}

/**
 * `GET /player/attempts` (operation `listAttempts`).
 * The participant's own scored attempts, by stage and attempt number.
 *
 * @param stage - one stage; both stages when omitted
 */
export function listAttempts(stage?: 1 | 2): Promise<AttemptListResponse> {
  return notImplemented(FEATURE.PLAYER_APP, stage);
}

/**
 * `GET /player/attempts/{attemptId}/replay` (operation `getAttemptReplay`).
 * Every recorded step of one own attempt, with the frozen model and the scene.
 *
 * @param attemptId - id of the attempt
 */
export function getAttemptReplay(attemptId: string): Promise<AttemptReplay> {
  return notImplemented(FEATURE.PLAYER_APP, attemptId);
}
