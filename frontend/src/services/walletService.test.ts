import { afterEach, describe, expect, it, vi } from 'vitest';

import { type FakeHttp, fakeHttp } from '@/test/fakes/fakeHttp';
import { aShopItem } from '@/test/playerBuilders';

// eslint-disable-next-line @typescript-eslint/consistent-type-imports -- the type of a module loaded afresh per test
type Service = typeof import('./walletService');

let fake: FakeHttp;

/** A fresh `httpClient` per test: `ensureCsrf` remembers its request for the life of the module. */
async function load(handler: Parameters<typeof fakeHttp>[1] = () => ({ status: 200, data: {} })): Promise<Service> {
  vi.resetModules();
  const client = await import('./httpClient');
  fake = fakeHttp(client.http, handler);
  return import('./walletService');
}

afterEach(() => {
  fake.restore();
});

describe('walletService', () => {
  // Red when the service catches the error and returns null (the caller would then not see the refusal).
  it('T04 gets the shop, posts upgrades after /csrf, gets the transactions; an ApiProblem 422 rejects unchanged', async () => {
    const service = await load((config) =>
      config.url === '/player/upgrades'
        ? {
            status: 422,
            data: { type: 'urn:neurorobot:problem:insufficient-balance', title: 'Insufficient balance', status: 422, code: 'INSUFFICIENT_BALANCE' },
          }
        : { status: 200, data: { items: [] } },
    );

    await service.getShopCatalogue();
    await service.getWalletHistory();
    const rejection = await service
      .purchaseUpgrade({ commandId: 'c1', expectedStateVersion: 7, upgradeKey: 'sensor-left' })
      .then(() => null, (error: unknown) => error);

    expect(fake.requests.map((r) => `${(r.method ?? '').toUpperCase()} ${r.url ?? ''}`)).toEqual([
      'GET /player/shop',
      'GET /player/wallet/transactions',
      'GET /csrf',
      'POST /player/upgrades',
    ]);
    const { ApiProblem } = await import('./httpClient');
    expect(rejection).toBeInstanceOf(ApiProblem);
    expect(rejection).toMatchObject({ status: 422, code: 'INSUFFICIENT_BALANCE' });
  });
});

describe('walletService world texts', () => {
  // Red when `getShopCatalogue` returns the server's items: the shop would read English item titles.
  it('X05f getShopCatalogue returns the known items in Ukrainian and an unknown item unchanged', async () => {
    const service = await load(() => ({ status: 200, data: { stage: 2, walletBalance: 50, items: [aShopItem({ key: 'sensor.hazard_ahead', title: 'Danger sensor' }), aShopItem({ key: 'unlisted', title: 'Other' })] } }));

    const { items } = await service.getShopCatalogue();

    expect(items.map((item) => item.title)).toEqual(['Датчик небезпеки', 'Other']);
  });
});

