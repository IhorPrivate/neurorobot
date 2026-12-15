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
    // an unlisted world passes through unchanged; the localized case is X05e
    const body = { items: [aWorldSummary({ worldKey: 'unlisted' })] };
    fake = fakeHttp(client.http, () => ({ status: 200, data: body }));

    await expect(service.listWorlds()).resolves.toEqual(body);

    expect(fake.requests).toHaveLength(1);
    expect(fake.requests[0]).toMatchObject({ method: 'get', url: '/admin/worlds' });
  });

  // Red when `listWorlds` returns the server's summaries: the create form would offer `Robotics` and English level names.
  it('X05e listWorlds returns the title, description and level names in Ukrainian', async () => {
    vi.resetModules();
    const client = await import('./httpClient');
    const service = await import('./worldService');
    fake = fakeHttp(client.http, () => ({ status: 200, data: { items: [aWorldSummary({ title: 'Robotics', levels: [{ stageNo: 1, name: 'Architect' }, { stageNo: 2, name: 'Trainer' }] })] } }));

    const { items } = await service.listWorlds();

    expect(items[0]).toMatchObject({ title: 'Робототехніка', levels: [{ stageNo: 1, name: 'Архітектор' }, { stageNo: 2, name: 'Тренер' }] });
  });
});
