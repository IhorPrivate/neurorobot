import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import { type FakeHttp, fakeHttp } from '@/test/fakes/fakeHttp';
import { aProblem, aScreenSession, SESSION_ID, TOKEN } from '@/test/screenBuilders';
import { aBoard } from '@/test/uiKitBuilders';

import { http, isApiProblem } from './httpClient';
import { getLeaderboard, getScreenSession, openScreenAccess } from './screenService';

let fake: FakeHttp;
afterEach(() => {
  fake.restore();
});

describe('screenService', () => {
  beforeEach(() => {
    fake = fakeHttp(http, () => ({ status: 200, data: {} }));
  });

  // Red when ensureCsrf() is skipped: no GET /csrf before the POST.
  it('T13 openScreenAccess sends GET /csrf first, then POST with { token }; a 401 becomes ApiProblem', async () => {
    await openScreenAccess(SESSION_ID, { token: TOKEN });
    const [csrf, access] = fake.requests.slice(-2);
    expect(csrf).toMatchObject({ method: 'get', url: '/csrf' });
    expect(access).toMatchObject({ method: 'post', url: `/screen/${SESSION_ID}/access` });
    expect(JSON.parse(access?.data as string)).toEqual({ token: TOKEN });

    fake.restore();
    fake = fakeHttp(http, () => ({
      status: 401,
      data: { type: 'urn:x', title: 't', status: 401, code: 'SCREEN_TOKEN_INVALID' },
    }));
    const error: unknown = await openScreenAccess(SESSION_ID, { token: TOKEN }).catch((e: unknown) => e);
    expect(isApiProblem(error, 'SCREEN_TOKEN_INVALID')).toBe(true);
  });

  // Red when the two paths are swapped.
  it('T14 getScreenSession and getLeaderboard GET their routes (id encoded); 501 is an ApiProblem', async () => {
    const screen = aScreenSession('LOBBY');
    const board = aBoard();
    fake.restore();
    fake = fakeHttp(http, (c) => ({ status: 200, data: c.url?.endsWith('/session') === true ? screen : board }));
    await expect(getScreenSession('a b/c')).resolves.toEqual(screen);
    await expect(getLeaderboard('a b/c')).resolves.toEqual(board);
    expect(fake.requests.map((r) => r.url)).toEqual(['/screen/a%20b%2Fc/session', '/screen/a%20b%2Fc/leaderboard']);

    fake.restore();
    const problem = aProblem(501, 'INTERNAL_ERROR').problem;
    fake = fakeHttp(http, () => ({ status: 501, data: problem }));
    const error: unknown = await getLeaderboard(SESSION_ID).catch((e: unknown) => e);
    expect(isApiProblem(error) && error.status).toBe(501);
  });

  // Red when `getScreenSession` returns the server's world title: the projector header would read `Robotics`.
  it('X05g getScreenSession returns the worldTitle in Ukrainian', async () => {
    fake.restore();
    fake = fakeHttp(http, () => ({ status: 200, data: aScreenSession('LOBBY', { worldTitle: 'Robotics' }) }));

    await expect(getScreenSession(SESSION_ID)).resolves.toMatchObject({ worldTitle: 'Робототехніка' });
  });
});
