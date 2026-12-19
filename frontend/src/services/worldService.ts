import { http } from '@/services/httpClient';
import type { WorldListResponse } from '@/types';
import { localizeWorldSummary } from '@/utils/worldTexts';

/*
 * Module `worlds`: installed thematic worlds (docs/architecture.md f.1). Every function returns the response body; a non-2xx answer rejects with
 * `ApiProblem`. Mutations await `ensureCsrf()` first. Paths are relative to /api/v1.
 */

/**
 * `GET /admin/worlds` (operation `listWorlds`).
 * Installed active worlds the teacher can choose from.
 */
export async function listWorlds(): Promise<WorldListResponse> {
  const response = await http.get<WorldListResponse>('/admin/worlds');
  return { ...response.data, items: response.data.items.map((w) => localizeWorldSummary(w)) };
}
