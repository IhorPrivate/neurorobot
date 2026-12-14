import { afterEach, describe, expect, it, vi } from 'vitest';

import { aDashboard, aSessionOf, aSummary } from '@/test/adminBuilders';
import { type FakeHandler, type FakeHttp, fakeHttp } from '@/test/fakes/fakeHttp';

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
    ['pause', { ...COMMAND, message: 'Тише' }],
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
    const dashboard = aDashboard();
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
