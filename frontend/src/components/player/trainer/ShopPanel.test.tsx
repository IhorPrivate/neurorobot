import { act, render, screen, within } from '@testing-library/react';
import type { ReactElement, ReactNode } from 'react';
import { MemoryRouter } from 'react-router';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ConnectionProvider, type ConnectionContextValue } from '@/context/ConnectionContext';
import { PlayerContext, type PlayerContextValue } from '@/context/PlayerContext';
import { WorldProvider } from '@/context/WorldContext';
import { COMMAND_TEXTS, PROBLEM_TEXTS } from '@/constants/playerTexts';
import { TRAINER_TEXTS } from '@/constants/trainerTexts';
import { getShopCatalogue, purchaseUpgrade } from '@/services/walletService';
import { aPlayerSnapshot, aShopItem, renderWithPlayer } from '@/test/playerBuilders';
import { aModel } from '@/test/playerBuilders';
import type { PlayerSnapshot, PurchaseResponse, ShopItemDto } from '@/types';

import { ShopPanel } from './ShopPanel';

vi.mock('@/services/walletService');

const BUY = TRAINER_TEXTS.SHOP.BUY;
const LEFT = aShopItem({ key: 'sensor-left', title: 'Левый датчик', price: 20 });
const RIGHT = aShopItem({ key: 'sensor-right', title: 'Правый датчик', price: 30 });

/** All providers around the subject; a rerender with another snapshot changes the state version the hooks watch. */
function Versioned({ snapshot, children }: { snapshot: PlayerSnapshot; children: ReactNode }): ReactElement {
  const player: PlayerContextValue = { snapshot, liveAttempt: null, liveTraining: null, loading: false, error: null, dispatch: vi.fn(), refresh: () => Promise.resolve() };
  const connection: ConnectionContextValue = { status: 'online', syncing: false, lastSyncAt: null, resync: () => Promise.resolve(), noteVersions: vi.fn() };
  return (
    <MemoryRouter>
      <ConnectionProvider value={connection}>
        <PlayerContext value={player}>
          <WorldProvider world={snapshot.world}>{children}</WorldProvider>
        </PlayerContext>
      </ConnectionProvider>
    </MemoryRouter>
  );
}

function card(title: string): HTMLElement {
  const item = screen.getByText(title).closest('li');
  if (item === null) throw new Error(`no card ${title}`);
  return item;
}

function bought(stateVersion: number): PurchaseResponse {
  return { stateVersion, purchase: {} as PurchaseResponse['purchase'], walletBalance: 80, model: null };
}

function catalogue(items: Array<ReturnType<typeof aShopItem>>): void {
  vi.mocked(getShopCatalogue).mockResolvedValue({ stage: 2, walletBalance: 100, items });
}

beforeEach(() => {
  catalogue([LEFT, RIGHT]);
});

afterEach(() => {
  vi.useRealTimers();
});

describe('ShopPanel', () => {
  // Red when the pending guard is dropped: a double click sends twice or the busy button stays enabled;
  // also red when the reason texts are mixed up (unavailable, owned, not enough points).
  it('T73 ShopPanel: buying a sensor sends upgradeKey; a double click sends once; reasons as text in the order unavailableReason > owned > balance', async () => {
    const user = userEvent.setup();
    let finish: (response: PurchaseResponse) => void = () => undefined;
    vi.mocked(purchaseUpgrade).mockImplementation(
      () =>
        new Promise<PurchaseResponse>((resolve) => {
          finish = resolve;
        }),
    );
    const view = renderWithPlayer(<ShopPanel />, { snapshot: aPlayerSnapshot({ stage: 2, walletBalance: 25 }) });
    await screen.findByText('Левый датчик');
    expect(view.container).toHaveTextContent(`${TRAINER_TEXTS.SHOP.BALANCE}: ${TRAINER_TEXTS.COMMON.POINTS(25)}`);
    const left = within(card('Левый датчик')).getByRole('button', { name: BUY });
    expect(left).toBeEnabled();
    expect(within(card('Правый датчик')).getByRole('button', { name: BUY })).toBeDisabled();
    expect(within(card('Правый датчик')).getByRole('button', { name: BUY })).toHaveAccessibleDescription(TRAINER_TEXTS.SHOP.NOT_ENOUGH);

    await user.dblClick(left);

    expect(purchaseUpgrade).toHaveBeenCalledTimes(1);
    expect(purchaseUpgrade).toHaveBeenCalledWith({ commandId: expect.stringMatching(/^[0-9a-f-]{36}$/) as string, expectedStateVersion: 7, upgradeKey: 'sensor-left' });
    expect(left).toBeDisabled();
    expect(left).toHaveAttribute('aria-busy', 'true');
    await act(async () => {
      finish(bought(8));
      await Promise.resolve();
    });
    expect(view.dispatch).toHaveBeenCalledWith({ type: 'state/patched', stateVersion: 8, patch: { walletBalance: 80 } });
    view.unmount();

    // Reasons: the server's unavailable reason, an owned sensor (no button), too few points.
    catalogue([
      aShopItem({ key: 'a', title: 'Закрытый', available: false, unavailableReason: 'UPGRADE_NOT_AVAILABLE' }),
      aShopItem({ key: 'b', title: 'Купленный', available: false, unavailableReason: 'UPGRADE_ALREADY_OWNED' }),
      aShopItem({ key: 'c', title: 'Дорогой', price: 500 }),
    ]);
    renderWithPlayer(<ShopPanel />, { snapshot: aPlayerSnapshot({ stage: 2, ownedUpgradeKeys: ['b'] }) });
    await screen.findByText('Закрытый');
    expect(within(card('Закрытый')).getByRole('button', { name: BUY })).toHaveAccessibleDescription(PROBLEM_TEXTS.UPGRADE_NOT_AVAILABLE);
    expect(within(card('Купленный')).queryByRole('button')).not.toBeInTheDocument();
    expect(card('Купленный')).toHaveTextContent(TRAINER_TEXTS.SHOP.BOUGHT);
    expect(within(card('Дорогой')).getByRole('button', { name: BUY })).toHaveAccessibleDescription(TRAINER_TEXTS.SHOP.NOT_ENOUGH);
  });

  // Red when every click makes a new commandId: a purchase lost to the network would charge twice.
  it('T74 ShopPanel: a purchase lost to a network error and clicked again reuses the commandId', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
    vi.mocked(purchaseUpgrade).mockRejectedValue(new Error('Network Error'));
    renderWithPlayer(<ShopPanel />, { snapshot: aPlayerSnapshot({ stage: 2 }) });
    await screen.findByText('Левый датчик');
    const buy = within(card('Левый датчик')).getByRole('button', { name: BUY });

    await user.click(buy);
    await act(async () => {
      await vi.advanceTimersByTimeAsync(1000);
      await vi.advanceTimersByTimeAsync(3000);
    });
    expect(await screen.findByRole('alert')).toHaveTextContent(COMMAND_TEXTS.NETWORK);
    expect(purchaseUpgrade).toHaveBeenCalledTimes(3);

    vi.mocked(purchaseUpgrade).mockResolvedValueOnce(bought(8));
    await user.click(within(card('Левый датчик')).getByRole('button', { name: BUY }));

    expect(purchaseUpgrade).toHaveBeenCalledTimes(4);
    const ids = vi.mocked(purchaseUpgrade).mock.calls.map(([body]) => body.commandId);
    expect(new Set(ids).size).toBe(1);
    expect(vi.mocked(purchaseUpgrade).mock.calls.every(([body]) => body.upgradeKey === 'sensor-left' && body.expectedStateVersion === 7)).toBe(true);
  });

  // Red when a stale catalogue overwrites the newer one, a failure empties the shop, the loading text is missing,
  // or a purchase that returns a model leaves `currentModel` out of the patch.
  it('T112 ShopPanel: loading text, failed catalogue shows the empty text, stale answer ignored, a purchase returning a model patches currentModel', async () => {
    const user = userEvent.setup();
    let late: (value: { stage: number; walletBalance: number; items: ShopItemDto[] }) => void = () => undefined;
    vi.mocked(getShopCatalogue)
      .mockImplementationOnce(() => new Promise((resolve) => { late = resolve; }))
      .mockResolvedValueOnce({ stage: 2, walletBalance: 100, items: [RIGHT] })
      .mockRejectedValueOnce(new Error('offline'));
    const at = (version: number): ReactElement => (
      <Versioned snapshot={aPlayerSnapshot({ stage: 2, version })}>
        <ShopPanel />
      </Versioned>
    );
    const view = render(at(7));
    expect(screen.getByText(TRAINER_TEXTS.SHOP.LOADING)).toBeVisible();
    view.rerender(at(8));
    expect(await screen.findByText('Правый датчик')).toBeVisible();
    await act(async () => {
      late({ stage: 2, walletBalance: 100, items: [LEFT] });
      await Promise.resolve();
    });
    expect(screen.queryByText('Левый датчик')).not.toBeInTheDocument();
    view.rerender(at(9));
    await vi.waitFor(() => {
      expect(getShopCatalogue).toHaveBeenCalledTimes(3);
    });
    await act(async () => {
      await Promise.resolve();
    });
    expect(screen.getByText('Правый датчик')).toBeVisible();
    view.unmount();

    vi.mocked(getShopCatalogue).mockRejectedValue(new Error('offline'));
    const empty = renderWithPlayer(<ShopPanel />, { snapshot: aPlayerSnapshot({ stage: 2 }) });
    expect(await screen.findByText(TRAINER_TEXTS.SHOP.EMPTY)).toBeVisible();
    empty.unmount();

    catalogue([LEFT]);
    const model = aModel({ id: 'with-sensor', revision: 2, origin: 'UPGRADE' }, [5, 3]);
    vi.mocked(purchaseUpgrade).mockResolvedValue({ ...bought(8), model });
    const buying = renderWithPlayer(<ShopPanel />, { snapshot: aPlayerSnapshot({ stage: 2 }) });
    await user.click(await screen.findByRole('button', { name: BUY }));
    await vi.waitFor(() => {
      expect(buying.dispatch).toHaveBeenCalledWith({ type: 'state/patched', stateVersion: 8, patch: { walletBalance: 80, currentModel: model } });
    });
  });

  // Red when an item that is not available without a reason shows no text, so the pupil sees a dead button.
  it('T113 ShopPanel: an item not available without a reason shows "Сейчас недоступно"', async () => {
    catalogue([aShopItem({ key: 'x', title: 'Скрытый датчик', available: false, unavailableReason: null })]);
    renderWithPlayer(<ShopPanel />, { snapshot: aPlayerSnapshot({ stage: 2 }) });

    expect(await screen.findByRole('button', { name: BUY })).toHaveAccessibleDescription(TRAINER_TEXTS.SHOP.NOT_AVAILABLE);
  });

  // Red when the catalogue is requested before a snapshot exists.
  it('T122 ShopPanel: without a snapshot nothing is requested and the empty text shows', () => {
    renderWithPlayer(<ShopPanel />, { snapshot: null });

    expect(getShopCatalogue).not.toHaveBeenCalled();
    expect(screen.getByText(TRAINER_TEXTS.SHOP.EMPTY)).toBeVisible();
  });
});
