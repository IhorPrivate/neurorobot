import { FEATURE } from '@/constants/features';
import type { AdminLoginRequest, AdminMeResponse } from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/*
 * Module `auth`: teacher login, logout and identity.
 * Stubs of the skeleton: signatures are frozen (docs/architecture.md f.1), bodies belong to
 * feature/14-admin-app. Every function returns the response body; a non-2xx answer rejects with
 * `ApiProblem`. Mutations await `ensureCsrf()` first. Paths are relative to /api/v1.
 */

/**
 * `POST /admin/login` (operation `adminLogin`).
 * Teacher login. Sets the cookie nr_admin.
 *
 * @param body - username and password
 */
export function adminLogin(body: AdminLoginRequest): Promise<AdminMeResponse> {
  return notImplemented(FEATURE.ADMIN_APP, body);
}

/**
 * `POST /admin/logout` (operation `adminLogout`).
 * Revokes the admin token and clears the cookie.
 */
export function adminLogout(): Promise<void> {
  return notImplemented(FEATURE.ADMIN_APP);
}

/**
 * `GET /admin/me` (operation `getAdminMe`).
 * The authenticated teacher.
 */
export function getAdminMe(): Promise<AdminMeResponse> {
  return notImplemented(FEATURE.ADMIN_APP);
}
