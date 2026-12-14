import { afterEach, describe, expect, it, vi } from 'vitest';

import { aMe, aProblem } from '@/test/adminBuilders';
import { type FakeHandler, type FakeHttp, fakeHttp, networkError } from '@/test/fakes/fakeHttp';

/* eslint-disable @typescript-eslint/consistent-type-imports -- types of modules loaded afresh per test */
type HttpClientModule = typeof import('./httpClient');
type AuthModule = typeof import('./authService');
/* eslint-enable @typescript-eslint/consistent-type-imports */

let fake: FakeHttp;

/** A fresh module graph per test: `ensureCsrf` remembers its request for the life of the module. */
async function load(handler: FakeHandler): Promise<{ client: HttpClientModule; auth: AuthModule }> {
  vi.resetModules();
  const client = await import('./httpClient');
  const auth = await import('./authService');
  fake = fakeHttp(client.http, handler);
  return { client, auth };
}

afterEach(() => {
  fake.restore();
});

describe('authService', () => {
  // Red when `adminLogin` does not await `ensureCsrf()`: the POST would come first.
  it('T01 adminLogin awaits GET /csrf before POST /admin/login with the body and returns the body', async () => {
    const me = aMe();
    const { auth } = await load((config) => (config.method === 'get' ? { status: 200, data: { token: 't' } } : { status: 200, data: me }));

    const answer = await auth.adminLogin({ username: 'teacher', password: 'secret-pass' });

    expect(answer).toEqual(me);
    expect(fake.requests.map((r) => `${String(r.method)} ${String(r.url)}`)).toEqual(['get /csrf', 'post /admin/login']);
    expect(JSON.parse(String(fake.requests[1]?.data))).toEqual({ username: 'teacher', password: 'secret-pass' });
  });

  // Red when `getAdminMe` or `adminLogout` returns the axios response instead of the body, or a 401 is not an ApiProblem.
  it('T02 getAdminMe GETs /admin/me; adminLogout resolves undefined on 204; a 401 rejects with ApiProblem UNAUTHENTICATED', async () => {
    const me = aMe();
    const { auth } = await load((config) => {
      if (config.url === '/admin/me') return { status: 200, data: me };
      return { status: 204 };
    });

    await expect(auth.getAdminMe()).resolves.toEqual(me);
    expect(fake.requests[0]?.url).toBe('/admin/me');
    await expect(auth.adminLogout()).resolves.toBeUndefined();
    expect(fake.requests.map((r) => String(r.url))).toEqual(['/admin/me', '/csrf', '/admin/logout']);

    fake.restore();
    const problem = aProblem('UNAUTHENTICATED', 401).problem;
    const second = await load(() => ({ status: 401, data: problem }));
    const failure = await second.auth.getAdminMe().then(
      () => null,
      (error: unknown) => error,
    );
    expect(second.client.isApiProblem(failure, 'UNAUTHENTICATED')).toBe(true);
  });

  // Red when `toApiProblem` returns the raw network error or wraps an ApiProblem again.
  it('T02b toApiProblem keeps an ApiProblem and wraps a network failure as a status 0 problem', async () => {
    const { auth, client } = await load(() => ({ status: 200 }));
    // Built from the fresh module's class: `instanceof` is per module graph.
    const own = new client.ApiProblem(aProblem('RATE_LIMITED', 429).problem);
    const dead = networkError({} as never);

    expect(auth.toApiProblem(own)).toBe(own);
    const wrapped = auth.toApiProblem(dead);
    expect(client.isApiProblem(wrapped)).toBe(true);
    expect(wrapped.status).toBe(0);
  });
});
