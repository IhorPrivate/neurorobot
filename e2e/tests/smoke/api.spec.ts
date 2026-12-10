import { expect, test } from '@playwright/test';

import { API_PREFIX } from '../../fixtures/api';

// The backend behind the same origin as the SPA: nginx proxies /api (and /ws) in the compose stack.
// Both routes are real code of the skeleton and keep their answers when features arrive.
test.describe('REST API through the proxy', { tag: '@stack' }, () => {
  test('GET /csrf issues the double-submit token and its cookie', async ({ request }) => {
    const response = await request.get(`${API_PREFIX}/csrf`);

    expect(response.status()).toBe(200);
    expect(response.headers()['content-type']).toContain('application/json');
    const body = (await response.json()) as { token: string; headerName: string; cookieName: string };
    expect(body.headerName).toBe('X-XSRF-TOKEN');
    expect(body.cookieName).toBe('XSRF-TOKEN');
    expect(body.token.length).toBeGreaterThanOrEqual(16);
    const state = await request.storageState();
    expect(state.cookies.map((cookie) => cookie.name)).toContain('XSRF-TOKEN');
  });

  test('a teacher route without a cookie answers 401 as problem details', async ({ request }) => {
    const response = await request.get(`${API_PREFIX}/admin/me`);

    expect(response.status()).toBe(401);
    expect(response.headers()['content-type']).toContain('application/problem+json');
    const problem = (await response.json()) as { status: number; code: string };
    expect(problem.status).toBe(401);
    expect(typeof problem.code).toBe('string');
  });
});
