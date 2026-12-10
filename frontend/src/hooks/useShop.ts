import { FEATURE } from '@/constants/features';
import type { ApiProblem } from '@/services/httpClient';
import type { ShopItemDto } from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/** Result of `useShop`. */
export interface UseShopResult {
  items: ShopItemDto[];
  balance: number;
  buy: (upgradeKey: string) => Promise<void>;
  loading: boolean;
  pending: boolean;
  error: ApiProblem | null;
}

/**
 * Shop catalogue and purchase of upgrades.
 *
 * @returns items, balance, `buy` and the request states
 * @throws Error not implemented in the skeleton: feature/13-player-app
 */
export function useShop(): UseShopResult {
  return notImplemented(FEATURE.PLAYER_APP);
}
