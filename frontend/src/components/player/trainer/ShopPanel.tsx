import type { ReactElement } from 'react';

import { PrimaryButton } from '@/components/layout/PrimaryButton';
import { CommandMessage } from '@/components/player/shell/CommandMessage';
import { TRAINER_TEXTS } from '@/constants/trainerTexts';
import { useShop } from '@/hooks/useShop';

import styles from './ShopPanel.module.scss';

/** Sensor shop: price, bought mark, and the reason a button is off (such as not enough points). */
export function ShopPanel(): ReactElement {
  const shop = useShop();

  return (
    <section className={styles.shop} aria-labelledby="shop-heading">
      <h2 id="shop-heading" className={styles.heading}>
        {TRAINER_TEXTS.SHOP.HEADING}
      </h2>
      <p className={styles.balance}>
        {TRAINER_TEXTS.SHOP.BALANCE}: {TRAINER_TEXTS.COMMON.POINTS(shop.balance)}
      </p>
      {shop.loading && shop.cards.length === 0 && <p>{TRAINER_TEXTS.SHOP.LOADING}</p>}
      {!shop.loading && shop.cards.length === 0 && <p>{TRAINER_TEXTS.SHOP.EMPTY}</p>}
      <ul className={styles.list}>
        {shop.cards.map((card) => (
          <li key={card.key} className={styles.card}>
            <p className={styles.title}>{card.title}</p>
            <p className={styles.description}>{card.description}</p>
            <p className={styles.price}>{card.priceText}</p>
            {card.owned ? (
              <p className={styles.owned}>{TRAINER_TEXTS.SHOP.BOUGHT}</p>
            ) : (
              <PrimaryButton
                onClick={() => {
                  void shop.buy(card.key);
                }}
                pending={shop.pending}
                disabledReason={card.disabledReason}
              >
                {TRAINER_TEXTS.SHOP.BUY}
              </PrimaryButton>
            )}
          </li>
        ))}
      </ul>
      <CommandMessage message={shop.message} />
    </section>
  );
}
