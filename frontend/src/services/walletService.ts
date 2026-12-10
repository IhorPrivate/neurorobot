import { FEATURE } from '@/constants/features';
import type {
  PurchaseRequest,
  PurchaseResponse,
  ShopCatalogueResponse,
  WalletHistoryResponse,
} from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/*
 * Module `wallet`: shop catalogue, purchases and the transaction history.
 * Stubs of the skeleton: signatures are frozen (docs/architecture.md f.1), bodies belong to
 * feature/13-player-app. Every function returns the response body; a non-2xx answer rejects with
 * `ApiProblem`. Mutations await `ensureCsrf()` first. Paths are relative to /api/v1.
 */

/**
 * `GET /player/shop` (operation `getShopCatalogue`).
 * Shop catalogue of the session's world with prices, and what this participant may buy now.
 */
export function getShopCatalogue(): Promise<ShopCatalogueResponse> {
  return notImplemented(FEATURE.PLAYER_APP);
}

/**
 * `POST /player/upgrades` (operation `purchaseUpgrade`).
 * Buys an upgrade of kind SENSOR. Training packs are bought through `startTraining`.
 *
 * @param body - complete command with `commandId` and `expectedStateVersion`
 */
export function purchaseUpgrade(body: PurchaseRequest): Promise<PurchaseResponse> {
  return notImplemented(FEATURE.PLAYER_APP, body);
}

/**
 * `GET /player/wallet/transactions` (operation `getWalletHistory`).
 * Balance and the immutable list of grants and spends, newest first.
 */
export function getWalletHistory(): Promise<WalletHistoryResponse> {
  return notImplemented(FEATURE.PLAYER_APP);
}
