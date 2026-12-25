import { http } from './httpClient';
import type {
  AttemptListResponse,
  AttemptReplay,
  DecisionTraceResponse,
  ModelDiffResponse,
  ModelDto,
  ModelHistoryResponse,
} from '@/types';

import type { TraceQuery } from './modelService';

/*
 * Read-only teacher routes for the model and attempts of one participant.
 * Signatures are frozen (docs/architecture.md f.1). Every function returns the response body; a non-2xx answer rejects with
 * `ApiProblem`. Mutations await `ensureCsrf()` first. Paths are relative to /api/v1.
 */

/** Path prefix of one participant's inspector routes; ids are encoded. */
const base = (sessionId: string, participantId: string): string =>
  `/admin/sessions/${encodeURIComponent(sessionId)}/participants/${encodeURIComponent(participantId)}`;

/**
 * `GET /admin/sessions/{sessionId}/participants/{participantId}/model` (operation `inspectModel`).
 * Inspector. A participant's current model, or one of its versions.
 *
 * @param sessionId - id of the session
 * @param participantId - id of the participant
 * @param modelId - one version; the current model when omitted
 */
export function inspectModel(sessionId: string, participantId: string, modelId?: string): Promise<ModelDto> {
  return http
    .get<ModelDto>(`${base(sessionId, participantId)}/model`, { params: modelId === undefined ? undefined : { modelId } })
    .then((response) => response.data);
}

/**
 * `GET /admin/sessions/{sessionId}/participants/{participantId}/model/versions` (operation `inspectModelVersions`).
 * Inspector. Version history of a participant's model.
 *
 * @param sessionId - id of the session
 * @param participantId - id of the participant
 */
export function inspectModelVersions(sessionId: string, participantId: string): Promise<ModelHistoryResponse> {
  return http.get<ModelHistoryResponse>(`${base(sessionId, participantId)}/model/versions`).then((response) => response.data);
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
  return http
    .get<ModelDiffResponse>(`${base(sessionId, participantId)}/model/diff`, { params })
    .then((response) => response.data);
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
  const params = 'attemptId' in query ? { attemptId: query.attemptId, stepNo: query.stepNo } : { observation: query.observation.join(','), modelId: query.modelId };
  return http
    .get<DecisionTraceResponse>(`${base(sessionId, participantId)}/model/trace`, { params })
    .then((response) => response.data);
}

/**
 * `GET /admin/sessions/{sessionId}/participants/{participantId}/attempts` (operation `inspectAttempts`).
 * Inspector. A participant's scored attempts.
 *
 * @param sessionId - id of the session
 * @param participantId - id of the participant
 * @param stage - one stage, 1 to 5; every stage when omitted
 */
export function inspectAttempts(sessionId: string, participantId: string, stage?: number): Promise<AttemptListResponse> {
  return http
    .get<AttemptListResponse>(`${base(sessionId, participantId)}/attempts`, { params: stage === undefined ? undefined : { stage } })
    .then((response) => response.data);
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
  return http
    .get<AttemptReplay>(`${base(sessionId, participantId)}/attempts/${encodeURIComponent(attemptId)}/replay`)
    .then((response) => response.data);
}
