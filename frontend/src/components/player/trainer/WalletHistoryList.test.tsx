import { screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { TRAINER_TEXTS, WALLET_REASON_TEXTS } from '@/constants/trainerTexts';
import { getWalletHistory } from '@/services/walletService';
import { renderWithPlayer } from '@/test/playerBuilders';
import type { WalletTransactionDto } from '@/types';

import { WalletHistoryList } from './WalletHistoryList';

vi.mock('@/services/walletService');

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
});
