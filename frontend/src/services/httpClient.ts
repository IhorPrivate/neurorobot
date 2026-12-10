import axios, { type AxiosInstance, isAxiosError } from 'axios';

import { API_BASE_URL, CSRF_COOKIE_NAME, CSRF_HEADER_NAME } from '@/constants/api';
import type { ProblemCode, ProblemDetail } from '@/types';

/** Error of a non-2xx answer, built from the problem-details body. */
export class ApiProblem extends Error {
  /** HTTP status of the answer. */
  readonly status: number;
  /** Machine-readable code; decide on this, never on the text. */
  readonly code: ProblemCode;
  /** The complete problem-details body (field errors, current state version, retry delay). */
  readonly problem: ProblemDetail;

  /**
   * @param problem - the problem-details body of the answer
   */
  constructor(problem: ProblemDetail) {
    super(problem.detail ?? problem.title);
    this.name = 'ApiProblem';
    this.status = problem.status;
    this.code = problem.code;
    this.problem = problem;
  }
}

/**
 * Type guard, optionally for one code.
 *
 * @param error - a caught value
 * @param code - when given, the guard holds only for a problem with this code
 * @returns true for an `ApiProblem` (with that code); false for a network error or anything else
 */
export function isApiProblem(error: unknown, code?: ProblemCode): error is ApiProblem {
  return error instanceof ApiProblem && (code === undefined || error.code === code);
}

/** Narrows an error body to problem details: the members every NeuroRobot problem carries. */
function isProblemDetail(body: unknown): body is ProblemDetail {
  if (typeof body !== 'object' || body === null) return false;
  const candidate = body as Record<string, unknown>;
  return (
    typeof candidate.code === 'string' &&
    typeof candidate.status === 'number' &&
    typeof candidate.title === 'string' &&
    typeof candidate.type === 'string'
  );
}

/**
 * Turns a rejected request into what callers see. An answer with a status becomes an
 * `ApiProblem`: from its problem-details body, or as `INTERNAL_ERROR` with the real status when
 * the body is something else (a proxy error page). A request without an answer (network error,
 * timeout, abort) is passed on unchanged, so `isApiProblem` is false for it.
 */
function toRejection(error: unknown): Error {
  if (!isAxiosError<unknown>(error)) {
    return error instanceof Error ? error : new Error('Request failed', { cause: error });
  }
  if (error.response === undefined) return error;
  const { data, status, statusText } = error.response;
  if (isProblemDetail(data)) return new ApiProblem(data);
  return new ApiProblem({
    type: 'about:blank',
    title: statusText === '' ? `HTTP ${String(status)}` : statusText,
    status,
    code: 'INTERNAL_ERROR',
  });
}

/** The shared axios instance: baseURL /api/v1, withCredentials, XSRF cookie and header names set. */
export const http: AxiosInstance = axios.create({
  baseURL: API_BASE_URL,
  withCredentials: true,
  xsrfCookieName: CSRF_COOKIE_NAME,
  xsrfHeaderName: CSRF_HEADER_NAME,
  headers: { Accept: 'application/json, application/problem+json' },
});

http.interceptors.response.use(undefined, (error: unknown) => Promise.reject(toRejection(error)));

let csrfRequest: Promise<void> | null = null;

/**
 * Calls GET /csrf once per page load; every mutating service awaits it first. Concurrent callers
 * share the one request; a failed request is forgotten, so the next call tries again.
 *
 * @throws ApiProblem `RATE_LIMITED`, or the network error
 */
export function ensureCsrf(): Promise<void> {
  csrfRequest ??= http.get('/csrf').then(
    () => undefined,
    (error: unknown) => {
      csrfRequest = null;
      throw error;
    },
  );
  return csrfRequest;
}

/** A new UUID for a user intent; the same value is reused when that intent is retried. */
export function newCommandId(): string {
  return crypto.randomUUID();
}
