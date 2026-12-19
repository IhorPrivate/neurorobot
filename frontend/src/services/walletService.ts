import type {
  PurchaseRequest,
  PurchaseResponse,
  ShopCatalogueResponse,
  WalletHistoryResponse,
} from '@/types';
import { ensureCsrf, http } from '@/services/httpClient';
import { localizeShopItems } from '@/utils/worldTexts';

/*
 * Module `wallet`: shop catalogue, purchases and the transaction history.
 * Signatures are frozen (docs/architecture.md f.1). Every function returns the response body; a non-2xx answer rejects with
 * `ApiProblem`. Mutations await `ensureCsrf()` first. Paths are relative to /api/v1.
 */

/**
 * `GET /player/shop` (operation `getShopCatalogue`).
 * Shop catalogue of the session's world with prices, and what this participant may buy now.
 */
export function getShopCatalogue(): Promise<ShopCatalogueResponse> {
  return http.get<ShopCatalogueResponse>('/player/shop').then((r) => localizeShopItems(r.data));
}

/**
 * `POST /player/upgrades` (operation `purchaseUpgrade`).
 * Buys an upgrade of kind SENSOR. Training packs are bought through `startTraining`.
 *
 * @param body - complete command with `commandId` and `expectedStateVersion`
 */
export async function purchaseUpgrade(body: PurchaseRequest): Promise<PurchaseResponse> {
  await ensureCsrf();
  return (await http.post<PurchaseResponse>('/player/upgrades', body)).data;
}

/**
 * `GET /player/wallet/transactions` (operation `getWalletHistory`).
 * Balance and the immutable list of grants and spends, newest first.
 */
export function getWalletHistory(): Promise<WalletHistoryResponse> {
  return http.get<WalletHistoryResponse>('/player/wallet/transactions').then((r) => r.data);
}
