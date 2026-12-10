import { FEATURE } from '@/constants/features';
import type { WorldListResponse } from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/*
 * Module `worlds`: installed thematic worlds.
 * Stubs of the skeleton: signatures are frozen (docs/architecture.md f.1), bodies belong to
 * feature/14-admin-app. Every function returns the response body; a non-2xx answer rejects with
 * `ApiProblem`. Mutations await `ensureCsrf()` first. Paths are relative to /api/v1.
 */

/**
 * `GET /admin/worlds` (operation `listWorlds`).
 * Installed active worlds the teacher can choose from.
 */
export function listWorlds(): Promise<WorldListResponse> {
  return notImplemented(FEATURE.ADMIN_APP);
}
