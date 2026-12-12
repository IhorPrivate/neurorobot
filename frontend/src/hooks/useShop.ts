import { useEffect, useMemo, useState } from 'react';

import { usePlayerContext } from '@/context/PlayerContext';
import { useControlLock } from '@/hooks/useControlLock';
import { usePlayerCommand } from '@/hooks/usePlayerCommand';
import { usePlayerPermissions } from '@/hooks/usePlayerPermissions';
import type { ApiProblem } from '@/services/httpClient';
import { getShopCatalogue, purchaseUpgrade } from '@/services/walletService';
import type { PlayerSnapshot, PurchaseResponse, ShopItemDto } from '@/types';
import { disabledReason } from '@/utils/playerGuards';
import { buildShopCards, sensorItems, type ShopCardView } from '@/utils/shopView';

/** Result of `useShop`. */
export interface UseShopResult {
  /** Sensors of the catalogue. */
  items: ShopItemDto[];
  balance: number;
  buy: (upgradeKey: string) => Promise<void>;
  loading: boolean;
  pending: boolean;
  error: ApiProblem | null;
  /** Pupil text of the last refused or failed purchase; null when there is none. */
  message: string | null;
  /** Cards ready to draw: price, owned, reason the button is off. */
  cards: ShopCardView[];
}

interface Loaded {
  version: number;
  items: ShopItemDto[];
}

const NONE: ShopItemDto[] = [];

/**
 * Shop catalogue (sensors) and purchase of upgrades; the catalogue is requested again
 * whenever the participant's state version changes.
 *
 * @returns items, balance, `buy`, the cards and the request states
 */
export function useShop(): UseShopResult {
  const { snapshot, dispatch } = usePlayerContext();
  const lock = useControlLock();
  const permissions = usePlayerPermissions();
  const version = snapshot?.version ?? null;
  const [loaded, setLoaded] = useState<Loaded | null>(null);

  useEffect(() => {
    if (version === null) return;
    let cancelled = false;
    getShopCatalogue().then(
      (response) => {
        if (!cancelled) setLoaded({ version, items: response.items });
      },
      () => {
        if (!cancelled) setLoaded((prev) => ({ version, items: prev?.items ?? NONE }));
      },
    );
    return () => {
      cancelled = true;
    };
  }, [version]);

  const command = usePlayerCommand<string, PurchaseResponse>({
    send: (upgradeKey, envelope) => purchaseUpgrade({ ...envelope, upgradeKey }),
    stateVersionOf: (response) => response.stateVersion,
    onSuccess: (response) => {
      const patch: Partial<PlayerSnapshot> = { walletBalance: response.walletBalance };
      if (response.model !== null) patch.currentModel = response.model;
      dispatch({ type: 'state/patched', stateVersion: response.stateVersion, patch });
    },
  });

  const items = useMemo(() => sensorItems(loaded?.items ?? NONE), [loaded]);
  const balance = snapshot?.walletBalance ?? 0;
  const gate = disabledReason(lock, permissions.canBuy);
  const owned = snapshot?.ownedUpgradeKeys;
  const cards = useMemo(() => buildShopCards(items, balance, gate, owned ?? []), [items, balance, gate, owned]);

  return {
    items,
    balance,
    buy: async (upgradeKey) => {
      await command.run(upgradeKey);
    },
    loading: version !== null && loaded?.version !== version,
    pending: command.pending,
    error: command.error,
    message: command.message,
    cards,
  };
}
