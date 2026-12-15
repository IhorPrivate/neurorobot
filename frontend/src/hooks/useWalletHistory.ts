import { useEffect, useState } from 'react';

import { usePlayerContext } from '@/context/PlayerContext';
import { getWalletHistory } from '@/services/walletService';
import type { WalletHistoryResponse } from '@/types';
import { buildWalletRows, type WalletRowView } from '@/utils/shopView';

/** Result of `useWalletHistory`. */
export interface UseWalletHistoryResult {
  history: WalletHistoryResponse | null;
  loading: boolean;
  /** Transactions ready to draw: reason text, signed amount, balance after. */
  rows: WalletRowView[];
}

interface Loaded {
  version: number;
  history: WalletHistoryResponse | null;
}

/**
 * Balance and transactions of the wallet; requested again whenever the state version changes.
 *
 * @returns the history, its loading state and the rows of the list
 */
export function useWalletHistory(): UseWalletHistoryResult {
  const { snapshot } = usePlayerContext();
  const version = snapshot?.version ?? null;
  const [loaded, setLoaded] = useState<Loaded | null>(null);

  useEffect(() => {
    if (version === null) return;
    let cancelled = false;
    getWalletHistory().then(
      (history) => {
        if (!cancelled) setLoaded({ version, history });
      },
      () => {
        if (!cancelled) setLoaded((prev) => ({ version, history: prev?.history ?? null }));
      },
    );
    return () => {
      cancelled = true;
    };
  }, [version]);

  const history = loaded?.history ?? null;
  return {
    history,
    loading: version !== null && loaded?.version !== version,
    rows: history === null ? [] : buildWalletRows(history.transactions),
  };
}
