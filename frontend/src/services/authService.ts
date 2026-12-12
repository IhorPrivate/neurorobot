import { ApiProblem, ensureCsrf, http, isApiProblem } from '@/services/httpClient';
import type { AdminLoginRequest, AdminMeResponse } from '@/types';

/*
 * Module `auth`: teacher login, logout and identity (docs/architecture.md f.1). Every function
 * returns the response body; a non-2xx answer rejects with `ApiProblem`. Mutations await
 * `ensureCsrf()` first. Paths are relative to /api/v1.
 */

/**
 * The problem of a failed call as one `ApiProblem`: the error itself when it is one, else a
 * status 0 problem (no answer: network error, timeout) that `problemText` shows as «no connection».
 *
 * @param error - a caught value
 */
export function toApiProblem(error: unknown): ApiProblem {
  if (isApiProblem(error)) return error;
  return new ApiProblem({ type: 'about:blank', title: 'No answer from the server', status: 0, code: 'INTERNAL_ERROR' });
}

/**
 * `POST /admin/login` (operation `adminLogin`).
 * Teacher login. Sets the cookie nr_admin.
 *
 * @param body - username and password
 */
export async function adminLogin(body: AdminLoginRequest): Promise<AdminMeResponse> {
  await ensureCsrf();
  const response = await http.post<AdminMeResponse>('/admin/login', body);
  return response.data;
}

/**
 * `POST /admin/logout` (operation `adminLogout`).
 * Revokes the admin token and clears the cookie.
 */
export async function adminLogout(): Promise<void> {
  await ensureCsrf();
  await http.post('/admin/logout');
}

/**
 * `GET /admin/me` (operation `getAdminMe`).
 * The authenticated teacher.
 */
export async function getAdminMe(): Promise<AdminMeResponse> {
  const response = await http.get<AdminMeResponse>('/admin/me');
  return response.data;
}
