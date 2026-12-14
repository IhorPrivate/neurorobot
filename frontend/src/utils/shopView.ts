import { PROBLEM_TEXTS } from '@/constants/playerTexts';
import { TRAINER_TEXTS, WALLET_REASON_TEXTS } from '@/constants/trainerTexts';
import type { ShopItemDto, WalletTransactionDto } from '@/types';
import { formatSigned } from '@/utils/numberFormat';

/** One sensor of the shop as the panel draws it. */
export interface ShopCardView {
  key: string;
  title: string;
  description: string;
  priceText: string;
  /** Already bought: the card shows `Куплено` and no button. */
  owned: boolean;
  /** Why the buy button is off; null when it works. */
  disabledReason: string | null;
}

/**
 * Sensors of the catalogue.
 *
 * @param items - the whole catalogue
 */
export function sensorItems(items: readonly ShopItemDto[]): ShopItemDto[] {
  return items.filter((item) => item.kind === 'SENSOR');
}

/**
 * Training packs sold at a stage.
 *
 * @param items - the whole catalogue
 * @param stage - the participant's stage
 */
export function packItems(items: readonly ShopItemDto[], stage: number): ShopItemDto[] {
  return items.filter((item) => item.kind === 'TRAINING_PACK' && item.stages.includes(stage));
}

/**
 * Why an item cannot be bought now.
 *
 * @param item - the catalogue entry
 * @param balance - points the participant has
 * @param gate - reason of the lock or of the server's permission, or null
 * @returns a text, or null when the purchase is possible
 */
export function itemBlockReason(item: ShopItemDto, balance: number, gate: string | null): string | null {
  if (!item.available) {
    return item.unavailableReason === null ? TRAINER_TEXTS.SHOP.NOT_AVAILABLE : PROBLEM_TEXTS[item.unavailableReason];
  }
  if (gate !== null) return gate;
  if (item.price > balance) return TRAINER_TEXTS.SHOP.NOT_ENOUGH;
  return null;
}

/**
 * Cards of the sensor shop.
 *
 * @param items - sensors of the catalogue
 * @param balance - points the participant has
 * @param gate - reason of the lock or of the server's permission, or null
 * @param ownedKeys - upgrades the participant owns
 */
export function buildShopCards(
  items: readonly ShopItemDto[],
  balance: number,
  gate: string | null,
  ownedKeys: readonly string[],
): ShopCardView[] {
  return items.map((item) => {
    const owned = ownedKeys.includes(item.key);
    return {
      key: item.key,
      title: item.title,
      description: item.description,
      priceText: TRAINER_TEXTS.COMMON.POINTS(item.price),
      owned,
      disabledReason: owned ? null : itemBlockReason(item, balance, gate),
    };
  });
}

/** One wallet transaction as the history list draws it. */
export interface WalletRowView {
  id: string;
  reasonText: string;
  /** `+40` or `−30` (U+2212). */
  amountText: string;
  positive: boolean;
  balanceText: string;
}

/**
 * Rows of the wallet history, newest first as the server sends them.
 *
 * @param transactions - transactions of the wallet
 */
export function buildWalletRows(transactions: readonly WalletTransactionDto[]): WalletRowView[] {
  return transactions.map((t) => ({
    id: t.id,
    reasonText: WALLET_REASON_TEXTS[t.reason],
    amountText: formatSigned(t.amount, 0),
    positive: t.amount > 0,
    balanceText: TRAINER_TEXTS.WALLET.AFTER(t.balanceAfter),
  }));
}
