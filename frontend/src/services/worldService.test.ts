import { afterEach, describe, expect, it, vi } from 'vitest';

import { aWorldSummary } from '@/test/adminBuilders';
import { type FakeHttp, fakeHttp } from '@/test/fakes/fakeHttp';

let fake: FakeHttp;

afterEach(() => {
  fake.restore();
});

describe('worldService', () => {
  // Red when the path is `/worlds` or the function returns the response instead of its body.
  it('T05 listWorlds GETs /admin/worlds and returns the body', async () => {
    vi.resetModules();
    const client = await import('./httpClient');
    const service = await import('./worldService');
    const body = { items: [aWorldSummary()] };
    fake = fakeHttp(client.http, () => ({ status: 200, data: body }));

    await expect(service.listWorlds()).resolves.toEqual(body);

    expect(fake.requests).toHaveLength(1);
    expect(fake.requests[0]).toMatchObject({ method: 'get', url: '/admin/worlds' });
  });
});
