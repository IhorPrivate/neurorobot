import type { AxiosInstance } from 'axios';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { type FakeHttp, fakeHttp } from '@/test/fakes/fakeHttp';

// eslint-disable-next-line @typescript-eslint/consistent-type-imports -- the type of a module loaded afresh per test
type Service = typeof import('./modelService');

let fake: FakeHttp;
let instance: AxiosInstance;

/** A fresh `httpClient` per test: `ensureCsrf` remembers its request for the life of the module. */
async function load(): Promise<Service> {
  vi.resetModules();
  const client = await import('./httpClient');
  instance = client.http;
  fake = fakeHttp(client.http, () => ({ status: 200, data: {} }));
  return import('./modelService');
}

/** `METHOD uri` of the last request, with the query string as it goes on the wire. */
function last(): string {
  const request = fake.requests.at(-1);
  if (request === undefined) throw new Error('no request was sent');
  return `${(request.method ?? 'get').toUpperCase()} ${instance.getUri(request)}`;
}

afterEach(() => {
  fake.restore();
});

describe('modelService', () => {
  // Red when the observation is sent as repeated parameters (`observation=1&observation=0&observation=1`) instead of one comma list.
  it('T02 builds the trace query: observation=1,0,1 (comma) or attemptId and stepNo; modelId, from and to are omitted when undefined; PUT architecture, PATCH weights, POST rollback', async () => {
    const service = await load();

    await service.getDecisionTrace({ observation: [1, 0, 1] });
    expect(last()).toBe('GET /api/v1/player/model/trace?observation=1,0,1');
    await service.getDecisionTrace({ observation: [0, 1], modelId: 'm1' });
    expect(last()).toBe('GET /api/v1/player/model/trace?observation=0,1&modelId=m1');
    await service.getDecisionTrace({ attemptId: 'a1', stepNo: 3 });
    expect(last()).toBe('GET /api/v1/player/model/trace?attemptId=a1&stepNo=3');

    await service.getModel();
    expect(last()).toBe('GET /api/v1/player/model');
    await service.getModel('m7');
    expect(last()).toBe('GET /api/v1/player/model?modelId=m7');
    await service.getModelDiff();
    expect(last()).toBe('GET /api/v1/player/model/diff');
    await service.getModelDiff({ to: 'm2' });
    expect(last()).toBe('GET /api/v1/player/model/diff?to=m2');
    await service.getModelDiff({ from: 'm1', to: 'm2' });
    expect(last()).toBe('GET /api/v1/player/model/diff?from=m1&to=m2');
    await service.listModelVersions();
    expect(last()).toBe('GET /api/v1/player/model/versions');

    await service.changeArchitecture({ commandId: 'c1', expectedStateVersion: 7, hiddenLayerSizes: [2] });
    expect(last()).toBe('PUT /api/v1/player/model/architecture');
    await service.patchWeights({ commandId: 'c2', expectedStateVersion: 8, changes: [] });
    expect(last()).toBe('PATCH /api/v1/player/model/weights');
    await service.rollbackModel({ commandId: 'c3', expectedStateVersion: 9, modelId: 'm1' });
    expect(last()).toBe('POST /api/v1/player/model/rollback');
    expect(fake.requests.filter((r) => r.url === '/csrf')).toHaveLength(1);
  });
});
