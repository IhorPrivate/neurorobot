import { afterEach, describe, expect, it, vi } from 'vitest';

import { type FakeHttp, fakeHttp } from '@/test/fakes/fakeHttp';

let fake: FakeHttp;

afterEach(() => {
  fake.restore();
});

describe('inspectorService', () => {
  // Red when a route drops its params (e.g. `stage`), or an id is not encoded.
  it('T06 F04 the six inspector routes use their paths and params', async () => {
    vi.resetModules();
    const client = await import('./httpClient');
    const service = await import('./inspectorService');
    fake = fakeHttp(client.http, () => ({ status: 200, data: { ok: true } }));
    const base = '/admin/sessions/s%201/participants/p%2F1';

    await service.inspectModel('s 1', 'p/1');
    await service.inspectModel('s 1', 'p/1', 'm1');
    await service.inspectModelVersions('s 1', 'p/1');
    await service.inspectModelDiff('s 1', 'p/1');
    await service.inspectModelDiff('s 1', 'p/1', { from: 'a', to: 'b' });
    await service.inspectDecisionTrace('s 1', 'p/1', { observation: [1, 0.5], modelId: 'm1' });
    await service.inspectDecisionTrace('s 1', 'p/1', { attemptId: 'at', stepNo: 3 });
    await service.inspectAttempts('s 1', 'p/1');
    await service.inspectAttempts('s 1', 'p/1', 2);
    await service.inspectAttemptReplay('s 1', 'p/1', 'a/1');
    // F04, red when: inspectAttempts no longer takes a stage above 2 (typecheck) or drops it
    await service.inspectAttempts('s 1', 'p/1', 5);

    const sent = fake.requests.map((r) => ({ url: String(r.url), params: r.params as unknown }));
    expect(sent).toEqual([
      { url: `${base}/model`, params: undefined },
      { url: `${base}/model`, params: { modelId: 'm1' } },
      { url: `${base}/model/versions`, params: undefined },
      { url: `${base}/model/diff`, params: undefined },
      { url: `${base}/model/diff`, params: { from: 'a', to: 'b' } },
      { url: `${base}/model/trace`, params: { observation: '1,0.5', modelId: 'm1' } },
      { url: `${base}/model/trace`, params: { attemptId: 'at', stepNo: 3 } },
      { url: `${base}/attempts`, params: undefined },
      { url: `${base}/attempts`, params: { stage: 2 } },
      { url: `${base}/attempts/a%2F1/replay`, params: undefined },
      { url: `${base}/attempts`, params: { stage: 5 } },
    ]);
    expect(fake.requests.every((r) => r.method === 'get')).toBe(true);
  });
});
