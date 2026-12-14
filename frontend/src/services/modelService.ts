import type {
  ArchitectureRequest,
  DecisionTraceResponse,
  ModelCommandResponse,
  ModelDiffResponse,
  ModelDto,
  ModelHistoryResponse,
  RollbackRequest,
  WeightsPatchRequest,
} from '@/types';
import { ensureCsrf, http } from '@/services/httpClient';

/*
 * Module `models`: the participant's own model, its versions, edits, diff and decision trace.
 * Signatures are frozen (docs/architecture.md f.1). Every function returns the response body; a non-2xx answer rejects with
 * `ApiProblem`. Mutations await `ensureCsrf()` first. Paths are relative to /api/v1.
 */

/** What to trace: a free observation on a model, or one recorded step of an attempt. */
export type TraceQuery =
  | { observation: number[]; modelId?: string }
  | { attemptId: string; stepNo: number };

/**
 * `GET /player/model` (operation `getCurrentModel`).
 * The participant's current model, or one of the participant's own versions.
 *
 * @param modelId - an own version; the current model when omitted
 */
export function getModel(modelId?: string): Promise<ModelDto> {
  return http.get<ModelDto>('/player/model', { params: { modelId } }).then((r) => r.data);
}

/**
 * `GET /player/model/versions` (operation `listModelVersions`).
 * Version history of the participant's model (newest first), for comparison and rollback.
 */
export function listModelVersions(): Promise<ModelHistoryResponse> {
  return http.get<ModelHistoryResponse>('/player/model/versions').then((r) => r.data);
}

/**
 * `PUT /player/model/architecture` (operation `changeArchitecture`).
 * Replaces the hidden layers. Creates a new model version with freshly initialised weights.
 *
 * @param body - complete command with `commandId` and `expectedStateVersion`
 */
export async function changeArchitecture(body: ArchitectureRequest): Promise<ModelCommandResponse> {
  await ensureCsrf();
  return (await http.put<ModelCommandResponse>('/player/model/architecture', body)).data;
}

/**
 * `PATCH /player/model/weights` (operation `patchWeights`).
 * Sets individual weights and biases by hand. Creates a new model version (MANUAL_WEIGHTS).
 *
 * @param body - complete command with `commandId` and `expectedStateVersion`
 */
export async function patchWeights(body: WeightsPatchRequest): Promise<ModelCommandResponse> {
  await ensureCsrf();
  return (await http.patch<ModelCommandResponse>('/player/model/weights', body)).data;
}

/**
 * `POST /player/model/rollback` (operation `rollbackModel`).
 * Makes an earlier own version current again, as a new version (ROLLBACK). Free of charge.
 *
 * @param body - complete command with `commandId` and `expectedStateVersion`
 */
export async function rollbackModel(body: RollbackRequest): Promise<ModelCommandResponse> {
  await ensureCsrf();
  return (await http.post<ModelCommandResponse>('/player/model/rollback', body)).data;
}

/**
 * `GET /player/model/diff` (operation `getModelDiff`).
 * Before and after of every weight and bias between two own versions.
 *
 * @param params - version ids; `to` defaults to the current model, `from` to the parent of `to`
 */
export function getModelDiff(params?: { from?: string; to?: string }): Promise<ModelDiffResponse> {
  return http.get<ModelDiffResponse>('/player/model/diff', { params }).then((r) => r.data);
}

/**
 * `GET /player/model/trace` (operation `getDecisionTrace`).
 * Show the math. The real forward pass of a model for one observation.
 *
 * @param query - a free observation, or a recorded step of an own attempt
 */
export function getDecisionTrace(query: TraceQuery): Promise<DecisionTraceResponse> {
  const params =
    'attemptId' in query
      ? { attemptId: query.attemptId, stepNo: query.stepNo }
      : { observation: query.observation.join(','), modelId: query.modelId };
  return http.get<DecisionTraceResponse>('/player/model/trace', { params }).then((r) => r.data);
}
