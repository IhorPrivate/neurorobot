import { act, render, screen } from '@testing-library/react';
import type { ReactElement, ReactNode } from 'react';
import { MemoryRouter } from 'react-router';

import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ConnectionProvider, type ConnectionContextValue } from '@/context/ConnectionContext';
import { PlayerContext, type PlayerContextValue } from '@/context/PlayerContext';
import { WorldProvider } from '@/context/WorldContext';
import { TRAINER_TEXTS, WALLET_REASON_TEXTS } from '@/constants/trainerTexts';
import { getWalletHistory } from '@/services/walletService';
import { renderWithPlayer } from '@/test/playerBuilders';
import { aPlayerSnapshot } from '@/test/playerBuilders';
import type { PlayerSnapshot, WalletHistoryResponse, WalletTransactionDto } from '@/types';

import { WalletHistoryList } from './WalletHistoryList';

vi.mock('@/services/walletService');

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

function aTransaction(overrides: Partial<WalletTransactionDto>): WalletTransactionDto {
  return {
    id: '55555555-5555-4555-8555-555555555555',
    amount: 40,
    balanceAfter: 140,
    reason: 'FIRST_SUCCESS',
    sourceType: 'ATTEMPT',
    sourceId: null,
    createdAt: '2026-12-10T09:20:00Z',
    ...overrides,
  };
}

beforeEach(() => {
  vi.mocked(getWalletHistory).mockResolvedValue({ balance: 110, transactions: [] });
});

describe('WalletHistoryList', () => {
  // Red when the plus sign of a grant is dropped, so the direction would show by colour alone.
  it('T76 WalletHistoryList: reason texts and signed amounts (+40, −30)', async () => {
    vi.mocked(getWalletHistory).mockResolvedValue({
      balance: 110,
      transactions: [
        aTransaction({ id: 't-2', amount: -30, balanceAfter: 110, reason: 'TRAINING_PURCHASE', sourceType: 'TRAINING_JOB' }),
        aTransaction({ id: 't-1', amount: 40, balanceAfter: 140, reason: 'FIRST_SUCCESS' }),
      ],
    });

    renderWithPlayer(<WalletHistoryList />);

    const rows = await screen.findAllByRole('listitem');
    expect(rows).toHaveLength(2);
    expect(rows[0]).toHaveTextContent(WALLET_REASON_TEXTS.TRAINING_PURCHASE);
    expect(rows[0]).toHaveTextContent('−30');
    expect(rows[0]).toHaveTextContent(TRAINER_TEXTS.WALLET.AFTER(110));
    expect(rows[1]).toHaveTextContent(WALLET_REASON_TEXTS.FIRST_SUCCESS);
    expect(rows[1]).toHaveTextContent('+40');
    expect(screen.getByText(TRAINER_TEXTS.WALLET.BALANCE(110))).toBeVisible();
  });

  // Red when the loading text is missing, a failure leaves the list loading or empties it after a success,
  // or an older answer overwrites the newer one.
  it('T114 WalletHistoryList: loading text, failed request shows the empty text, stale answer ignored', async () => {
    let late: (value: WalletHistoryResponse) => void = () => undefined;
    vi.mocked(getWalletHistory)
      .mockImplementationOnce(() => new Promise((resolve) => { late = resolve; }))
      .mockResolvedValueOnce({ balance: 70, transactions: [aTransaction({ id: 'new', reason: 'PERSONAL_BEST', amount: 5 })] })
      .mockRejectedValueOnce(new Error('offline'));
    const at = (version: number): ReactElement => (
      <Versioned snapshot={aPlayerSnapshot({ version })}>
        <WalletHistoryList />
      </Versioned>
    );
    const view = render(at(7));
    expect(screen.getByText(TRAINER_TEXTS.WALLET.LOADING)).toBeVisible();
    view.rerender(at(8));
    expect(await screen.findByText(TRAINER_TEXTS.WALLET.BALANCE(70))).toBeVisible();
    await act(async () => {
      late({ balance: 1, transactions: [] });
      await Promise.resolve();
    });
    expect(screen.getByText(TRAINER_TEXTS.WALLET.BALANCE(70))).toBeVisible();
    view.rerender(at(9));
    await vi.waitFor(() => {
      expect(getWalletHistory).toHaveBeenCalledTimes(3);
    });
    await act(async () => {
      await Promise.resolve();
    });
    expect(screen.getByText(WALLET_REASON_TEXTS.PERSONAL_BEST)).toBeVisible();
    view.unmount();

    vi.mocked(getWalletHistory).mockRejectedValue(new Error('offline'));
    renderWithPlayer(<WalletHistoryList />);
    expect(await screen.findByText(TRAINER_TEXTS.WALLET.EMPTY)).toBeVisible();
    expect(screen.queryByText(TRAINER_TEXTS.WALLET.LOADING)).not.toBeInTheDocument();
  });

  // Red when the history is requested before a snapshot exists.
  it('T123 WalletHistoryList: without a snapshot nothing is requested and the empty text shows', () => {
    renderWithPlayer(<WalletHistoryList />, { snapshot: null });

    expect(getWalletHistory).not.toHaveBeenCalled();
    expect(screen.getByText(TRAINER_TEXTS.WALLET.EMPTY)).toBeVisible();
  });
});
