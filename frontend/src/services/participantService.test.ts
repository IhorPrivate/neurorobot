import { afterEach, describe, expect, it, vi } from 'vitest';

import { type FakeHttp, fakeHttp } from '@/test/fakes/fakeHttp';
import { aPlayerSnapshot, aPlayerWorld } from '@/test/playerBuilders';

// eslint-disable-next-line @typescript-eslint/consistent-type-imports -- the type of a module loaded afresh per test
type Service = typeof import('./participantService');

let fake: FakeHttp;

/** A fresh `httpClient` per test: `ensureCsrf` remembers its request for the life of the module. */
async function load(): Promise<Service> {
  vi.resetModules();
  const client = await import('./httpClient');
  fake = fakeHttp(client.http, (config) => ({ status: 200, data: config.url === '/player/me/snapshot' ? aPlayerSnapshot() : { ok: true } }));
  return import('./participantService');
}

/** `METHOD /path` of every request sent, in order. */
function sent(): string[] {
  return fake.requests.map((r) => `${(r.method ?? 'get').toUpperCase()} ${r.url ?? ''}`);
}

afterEach(() => {
  fake.restore();
});

describe('participantService', () => {
  // Red when `setReady` (or any of the four commands) stops awaiting `ensureCsrf()`: its POST then has no /csrf call before it.
  it('T01 calls the 7 operations on their paths and methods; the four POST commands request /csrf first; the body is passed as given', async () => {
    const ready = { commandId: 'c1', expectedStateVersion: 7, ready: true };
    const complete = { commandId: 'c2', expectedStateVersion: 7, stage: 1 };
    const join = { commandId: 'c3', sessionCode: 'ABCD23', alias: 'Мишеня', robotName: 'Робик', avatar: { bodyColor: 'TEAL', eyeStyle: 'ROUND', detail: 'ANTENNA' } } as const;
    const recover = { sessionCode: 'ABCD23', recoveryCode: 'ABCD-2345' };
    const commands: Array<[string, (s: Service) => Promise<unknown>, unknown]> = [
      ['POST /join', (s) => s.joinSession(join), join],
      ['POST /recover', (s) => s.recoverParticipant(recover), recover],
      ['POST /player/ready', (s) => s.setReady(ready), ready],
      ['POST /player/stage/complete', (s) => s.completeStage(complete), complete],
    ];

    for (const [call, run, body] of commands) {
      // a fresh module each: /csrf is requested once per module, so only the first command would show it
      await run(await load());
      expect(sent(), call).toEqual(['GET /csrf', call]);
      expect(fake.requests[1]?.data, call).toBe(JSON.stringify(body));
      fake.restore();
    }

    const service = await load();
    await service.lookupSessionByCode('AB CD/23');
    await service.getPlayerSnapshot();
    await service.sendHeartbeat();
    expect(sent()).toEqual(['GET /sessions/by-code/AB%20CD%2F23', 'GET /player/me/snapshot', 'GET /csrf', 'POST /player/heartbeat']);
  });
});

describe('participantService world texts', () => {
  // Red when `getPlayerSnapshot` returns the server's world unchanged: the pupil would read the English title and sensor names.
  it('X05a getPlayerSnapshot returns the world with the Ukrainian texts', async () => {
    vi.resetModules();
    const client = await import('./httpClient');
    const world = aPlayerWorld({
      title: 'Robotics',
      observations: [{ key: 'wall_ahead', title: 'Wall ahead', description: 'x', min: 0, max: 1, base: true }],
    });
    fake = fakeHttp(client.http, () => ({ status: 200, data: aPlayerSnapshot({ world }) }));
    const service = await import('./participantService');

    const snapshot = await service.getPlayerSnapshot();

    expect(snapshot.world.title).toBe('Робототехніка');
    expect(snapshot.world.observations[0]?.title).toBe('Стіна попереду');
    expect(snapshot.world.levels.map((level) => level.name)).toEqual(['Архітектор', 'Тренер']);
  });

  // Red when `lookupSessionByCode` returns the server's world title: the join page would read `Robotics`.
  it('X05b lookupSessionByCode returns the Ukrainian worldTitle', async () => {
    vi.resetModules();
    const client = await import('./httpClient');
    fake = fakeHttp(client.http, () => ({ status: 200, data: { code: 'ABCD23', status: 'LOBBY', worldTitle: 'Robotics', participantCount: 4, maxParticipants: 30, joinable: true } }));
    const service = await import('./participantService');

    await expect(service.lookupSessionByCode('ABCD23')).resolves.toMatchObject({ worldTitle: 'Робототехніка', participantCount: 4 });
  });
});

