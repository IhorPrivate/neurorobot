import { FEATURE } from '@/constants/features';
import type { WalletHistoryResponse } from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/** Result of `useWalletHistory`. */
export interface UseWalletHistoryResult {
  history: WalletHistoryResponse | null;
  loading: boolean;
}

/**
 * Balance and transactions of the wallet.
 *
 * @returns the history and its loading state
 * @throws Error not implemented in the skeleton: feature/13-player-app
 */
export function useWalletHistory(): UseWalletHistoryResult {
  return notImplemented(FEATURE.PLAYER_APP);
}
