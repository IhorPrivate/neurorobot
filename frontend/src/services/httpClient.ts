import axios, { type AxiosInstance, type AxiosResponse, isAxiosError } from 'axios';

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

declare module 'axios' {
  interface AxiosRequestConfig {
    /** Set on the one repeat after `CSRF_INVALID`; axios `mergeConfig` copies unknown own keys as they are. */
    csrfRetried?: boolean;
  }
}

/**
 * Maps a rejection (see `toRejection`). A `403 CSRF_INVALID` of a request not yet repeated is
 * recovered once: the cached bootstrap is forgotten, `GET /csrf` runs again and the same request
 * (same body, so the same `commandId`) is sent with the header read from the new cookie.
 */
async function recoverOrReject(error: unknown): Promise<AxiosResponse> {
  const rejection = toRejection(error);
  const config = isAxiosError(error) ? error.config : undefined;
  if (config === undefined || !isApiProblem(rejection, 'CSRF_INVALID') || config.csrfRetried === true) throw rejection;
  csrfRequest = null;
  await ensureCsrf();
  return http.request({ ...config, csrfRetried: true });
}

http.interceptors.response.use(undefined, recoverOrReject);

/** A new UUID for a user intent; the same value is reused when that intent is retried. */
export function newCommandId(): string {
  // `crypto.randomUUID` exists only in a secure context (https or localhost); AWS without a domain serves plain http
  if (typeof crypto.randomUUID === 'function') return crypto.randomUUID();
  const hex = Array.from(crypto.getRandomValues(new Uint8Array(16)), (byte) => byte.toString(16).padStart(2, '0')).join('');
  const variant = ((Number.parseInt(hex.charAt(16), 16) & 0x3) | 0x8).toString(16);
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-4${hex.slice(13, 16)}-${variant}${hex.slice(17, 20)}-${hex.slice(20)}`;
}
