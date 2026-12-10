import { FEATURE } from '@/constants/features';
import type {
  AttemptListResponse,
  AttemptReplay,
  DecisionTraceResponse,
  ModelDiffResponse,
  ModelDto,
  ModelHistoryResponse,
} from '@/types';
import { notImplemented } from '@/utils/notImplemented';

import type { TraceQuery } from './modelService';

/*
 * Read-only teacher routes for the model and attempts of one participant.
 * Stubs of the skeleton: signatures are frozen (docs/architecture.md f.1), bodies belong to
 * feature/14-admin-app. Every function returns the response body; a non-2xx answer rejects with
 * `ApiProblem`. Mutations await `ensureCsrf()` first. Paths are relative to /api/v1.
 */

/**
 * `GET /admin/sessions/{sessionId}/participants/{participantId}/model` (operation `inspectModel`).
 * Inspector. A participant's current model, or one of its versions.
 *
 * @param sessionId - id of the session
 * @param participantId - id of the participant
 * @param modelId - one version; the current model when omitted
 */
export function inspectModel(sessionId: string, participantId: string, modelId?: string): Promise<ModelDto> {
  return notImplemented(FEATURE.ADMIN_APP, sessionId, participantId, modelId);
}

/**
 * `GET /admin/sessions/{sessionId}/participants/{participantId}/model/versions` (operation `inspectModelVersions`).
 * Inspector. Version history of a participant's model.
 *
 * @param sessionId - id of the session
 * @param participantId - id of the participant
 */
export function inspectModelVersions(sessionId: string, participantId: string): Promise<ModelHistoryResponse> {
  return notImplemented(FEATURE.ADMIN_APP, sessionId, participantId);
}

/**
 * `GET /admin/sessions/{sessionId}/participants/{participantId}/model/diff` (operation `inspectModelDiff`).
 * Inspector. Before and after between two versions of a participant's model.
 *
 * @param sessionId - id of the session
 * @param participantId - id of the participant
 * @param params - version ids; `to` defaults to the current model, `from` to the parent of `to`
 */
export function inspectModelDiff(
  sessionId: string,
  participantId: string,
  params?: { from?: string; to?: string },
): Promise<ModelDiffResponse> {
  return notImplemented(FEATURE.ADMIN_APP, sessionId, participantId, params);
}

/**
 * `GET /admin/sessions/{sessionId}/participants/{participantId}/model/trace` (operation `inspectDecisionTrace`).
 * Inspector. Show the math for a participant's model (same two modes as the player route).
 *
 * @param sessionId - id of the session
 * @param participantId - id of the participant
 * @param query - a free observation, or a recorded step of an attempt
 */
export function inspectDecisionTrace(
  sessionId: string,
  participantId: string,
  query: TraceQuery,
): Promise<DecisionTraceResponse> {
  return notImplemented(FEATURE.ADMIN_APP, sessionId, participantId, query);
}

/**
 * `GET /admin/sessions/{sessionId}/participants/{participantId}/attempts` (operation `inspectAttempts`).
 * Inspector. A participant's scored attempts.
 *
 * @param sessionId - id of the session
 * @param participantId - id of the participant
 * @param stage - one stage; both stages when omitted
 */
export function inspectAttempts(sessionId: string, participantId: string, stage?: 1 | 2): Promise<AttemptListResponse> {
  return notImplemented(FEATURE.ADMIN_APP, sessionId, participantId, stage);
}

/**
 * `GET /admin/sessions/{sessionId}/participants/{participantId}/attempts/{attemptId}/replay` (operation `inspectAttemptReplay`).
 * Inspector. Step-by-step replay of a participant's attempt.
 *
 * @param sessionId - id of the session
 * @param participantId - id of the participant
 * @param attemptId - id of the attempt
 */
export function inspectAttemptReplay(sessionId: string, participantId: string, attemptId: string): Promise<AttemptReplay> {
  return notImplemented(FEATURE.ADMIN_APP, sessionId, participantId, attemptId);
}
