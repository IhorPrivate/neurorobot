import type { AxiosInstance } from 'axios';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { type FakeHttp, fakeHttp } from '@/test/fakes/fakeHttp';

// eslint-disable-next-line @typescript-eslint/consistent-type-imports -- the type of a module loaded afresh per test
type Service = typeof import('./attemptService');

let fake: FakeHttp;
let instance: AxiosInstance;

/** A fresh `httpClient` per test: `ensureCsrf` remembers its request for the life of the module. */
async function load(): Promise<Service> {
  vi.resetModules();
  const client = await import('./httpClient');
  instance = client.http;
  fake = fakeHttp(client.http, () => ({ status: 200, data: {} }));
  return import('./attemptService');
}

/** `METHOD uri` of the last request as it goes on the wire. */
function last(): string {
  const request = fake.requests.at(-1);
  if (request === undefined) throw new Error('no request was sent');
  return `${(request.method ?? 'get').toUpperCase()} ${instance.getUri(request)}`;
}

afterEach(() => {
  fake.restore();
});

describe('attemptService', () => {
  // Red when `stage` is always sent (an undefined stage would then go out as `stage=` or a literal).
  it('T05 F04 posts /player/attempts after /csrf, sends ?stage=2 only when given, and encodes the replay path', async () => {
    const service = await load();

    await service.startAttempt({ commandId: 'c1', expectedStateVersion: 7 });
    expect(fake.requests.map((r) => `${(r.method ?? '').toUpperCase()} ${r.url ?? ''}`)).toEqual(['GET /csrf', 'POST /player/attempts']);

    await service.listAttempts();
    expect(last()).toBe('GET /api/v1/player/attempts');
    await service.listAttempts(2);
    expect(last()).toBe('GET /api/v1/player/attempts?stage=2');
    // F04, red when: listAttempts no longer takes a stage above 2 (typecheck) or drops it
    await service.listAttempts(5);
    expect(fake.requests.at(-1)?.params).toEqual({ stage: 5 });
    await service.getAttemptReplay('a/1 x');
    expect(last()).toBe('GET /api/v1/player/attempts/a%2F1%20x/replay');
  });
});
