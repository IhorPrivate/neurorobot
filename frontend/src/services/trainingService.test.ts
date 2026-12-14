import { afterEach, describe, expect, it, vi } from 'vitest';

import { type FakeHttp, fakeHttp } from '@/test/fakes/fakeHttp';

// eslint-disable-next-line @typescript-eslint/consistent-type-imports -- the type of a module loaded afresh per test
type Service = typeof import('./trainingService');

let fake: FakeHttp;

/** A fresh `httpClient` per test: `ensureCsrf` remembers its request for the life of the module. */
async function load(): Promise<Service> {
  vi.resetModules();
  const client = await import('./httpClient');
  fake = fakeHttp(client.http, () => ({ status: 200, data: {} }));
  return import('./trainingService');
}

afterEach(() => {
  fake.restore();
});

describe('trainingService', () => {
  // Red when the job id is put into the body of the POST instead of the path of the GET.
  it('T03 posts /player/train after /csrf and gets /player/train/{jobId} with the id encoded', async () => {
    const service = await load();
    const body = { commandId: 'c1', expectedStateVersion: 7, packKey: 'pack-100', strategy: 'EXPLORER' } as const;

    await service.startTraining(body);
    await service.getTrainingJob('job/1 x');

    expect(fake.requests.map((r) => `${(r.method ?? '').toUpperCase()} ${r.url ?? ''}`)).toEqual([
      'GET /csrf',
      'POST /player/train',
      'GET /player/train/job%2F1%20x',
    ]);
    expect(fake.requests[1]?.data).toBe(JSON.stringify(body));
  });
});
