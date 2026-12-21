import { afterEach, describe, expect, it, vi } from 'vitest';

import { aDashboard, aSessionOf, aSummary } from '@/test/adminBuilders';
import { type FakeHandler, type FakeHttp, fakeHttp } from '@/test/fakes/fakeHttp';
import { aWorld } from '@/test/uiKitBuilders';

/* eslint-disable @typescript-eslint/consistent-type-imports -- type of a module loaded afresh per test */
type SessionModule = typeof import('./sessionService');
/* eslint-enable @typescript-eslint/consistent-type-imports */

let fake: FakeHttp;

/** A fresh module graph per test: `ensureCsrf` remembers its request for the life of the module. */
async function load(handler: FakeHandler): Promise<SessionModule> {
  vi.resetModules();
  const client = await import('./httpClient');
  const service = await import('./sessionService');
  fake = fakeHttp(client.http, handler);
  return service;
}

const COMMAND = { commandId: 'c-1', expectedStateVersion: 4 };

afterEach(() => {
  fake.restore();
});

describe('sessionService commands', () => {
  // Red when two verbs swap their paths (e.g. `resume` posts to `/pause`).
  it.each([
    ['start', COMMAND],
    ['pause', { ...COMMAND, message: 'Тихіше' }],
    ['resume', COMMAND],
    ['unlock', { ...COMMAND, stage: 2 }],
    ['finish', COMMAND],
    ['cancel', COMMAND],
  ] as const)('T03 %s POSTs /admin/sessions/{id}/<verb> with the given body after /csrf', async (verb, body) => {
    const snapshot = aSessionOf(6);
    const service = await load(() => ({ status: 200, data: snapshot }));
    const call = {
      start: service.startSession,
      pause: service.pauseSession,
      resume: service.resumeSession,
      unlock: service.unlockStage,
      finish: service.finishSession,
      cancel: service.cancelSession,
    }[verb] as (id: string, request: typeof body) => Promise<unknown>;

    await expect(call('s1', body)).resolves.toEqual(snapshot);

    expect(fake.requests.map((r) => `${String(r.method)} ${String(r.url)}`)).toEqual(['get /csrf', `post /admin/sessions/s1/${verb}`]);
    expect(JSON.parse(String(fake.requests[1]?.data))).toEqual(body);
  });
});

describe('sessionService reads and rotation', () => {
  // Red when `encodeURIComponent` is removed from the id, or `rotateScreenToken` sends a body.
  it('T04 createSession, listAdminSessions, getAdminDashboard, rotateScreenToken use their paths; ids are URL-encoded', async () => {
    const created = { session: aSessionOf(1), joinUrl: 'u', screenUrl: 's', screenToken: 't' };
    const list = { items: [aSummary()] };
    // a world the dictionary does not know passes through unchanged; the localized case is X05c
    const dashboard = aDashboard({ world: aWorld({ worldKey: 'unlisted' }) });
    const link = { sessionId: 's/1', screenUrl: 'x', screenToken: 'y' };
    const service = await load((config) => {
      const url = String(config.url);
      if (url === '/csrf') return { status: 200, data: {} };
      if (url === '/admin/sessions' && config.method === 'post') return { status: 201, data: created };
      if (url === '/admin/sessions') return { status: 200, data: list };
      if (url.endsWith('/dashboard')) return { status: 200, data: dashboard };
      return { status: 200, data: link };
    });

    await expect(service.createSession({ commandId: 'c', worldKey: 'robotics', worldVersion: '1.0.0' })).resolves.toEqual(created);
    await expect(service.listAdminSessions()).resolves.toEqual(list);
    await expect(service.getAdminDashboard('a b/c')).resolves.toEqual(dashboard);
    await expect(service.rotateScreenToken('s/1')).resolves.toEqual(link);

    const sent = fake.requests.map((r) => `${String(r.method)} ${String(r.url)}`);
    expect(sent).toEqual([
      'get /csrf',
      'post /admin/sessions',
      'get /admin/sessions',
      'get /admin/sessions/a%20b%2Fc/dashboard',
      'post /admin/sessions/s%2F1/screen-token',
    ]);
    expect(fake.requests[4]?.data).toBeUndefined();
  });
});

describe('sessionService world texts', () => {
  // Red when `getAdminDashboard` returns the server's world: the teacher panel would read `Robotics`.
  it('X05c getAdminDashboard returns the world with the Ukrainian title', async () => {
    const service = await load(() => ({ status: 200, data: aDashboard({ world: aWorld({ title: 'Robotics' }) }) }));

    await expect(service.getAdminDashboard('s1')).resolves.toMatchObject({ world: { worldKey: 'robotics', title: 'Робототехніка' } });
  });

  // Red when `listAdminSessions` keeps the server's world titles: the session list would read `Robotics`.
  it('X05d listAdminSessions returns every worldTitle in Ukrainian; an unknown title stays', async () => {
    const service = await load(() => ({ status: 200, data: { items: [aSummary(aSessionOf(5), 'Robotics'), aSummary(aSessionOf(6), 'Other')] } }));

    const { items } = await service.listAdminSessions();

    expect(items.map((item) => item.worldTitle)).toEqual(['Робототехніка', 'Other']);
  });
});

describe('sessionService presentation', () => {
  // Red when `setPresentation` posts to another path, skips the CSRF bootstrap or drops the body.
  it('F08 setPresentation awaits /csrf, posts the body to the encoded path and returns the answer; a problem rejects as ApiProblem', async () => {
    const answer = { slideIndex: 3, version: 1 };
    const body = { commandId: 'c-1', expectedStateVersion: 0, slideIndex: 3 };
    const service = await load(() => ({ status: 200, data: answer }));

    await expect(service.setPresentation('a b/c', body)).resolves.toEqual(answer);

    expect(fake.requests.map((r) => `${String(r.method)} ${String(r.url)}`)).toEqual(['get /csrf', 'post /admin/sessions/a%20b%2Fc/presentation']);
    expect(JSON.parse(String(fake.requests[1]?.data))).toEqual(body);

    fake.restore();
    const refusing = await load((config) =>
      String(config.url) === '/csrf'
        ? { status: 200, data: {} }
        : { status: 409, data: { type: 'urn:neurorobot:problem:state_version_conflict', title: 'c', status: 409, code: 'STATE_VERSION_CONFLICT', currentStateVersion: 2 } },
    );
    await expect(refusing.setPresentation('s1', body)).rejects.toMatchObject({ name: 'ApiProblem', code: 'STATE_VERSION_CONFLICT' });
  });

  // Red when `getPresentation` reads another path (e.g. the screen route) or bootstraps CSRF for a GET.
  it('F30 getPresentation GETs the encoded /admin/sessions/{id}/presentation without /csrf and returns the answer; a problem rejects as ApiProblem', async () => {
    const answer = { slideIndex: 3, version: 1 };
    const service = await load(() => ({ status: 200, data: answer }));

    await expect(service.getPresentation('a b/c')).resolves.toEqual(answer);
    expect(fake.requests.map((r) => `${String(r.method)} ${String(r.url)}`)).toEqual(['get /admin/sessions/a%20b%2Fc/presentation']);

    fake.restore();
    const refusing = await load(() => ({ status: 403, data: { type: 'urn:neurorobot:problem:forbidden', title: 'f', status: 403, code: 'FORBIDDEN' } }));
    await expect(refusing.getPresentation('s1')).rejects.toMatchObject({ name: 'ApiProblem', code: 'FORBIDDEN' });
  });
});
