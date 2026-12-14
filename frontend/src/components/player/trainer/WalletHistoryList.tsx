import type { ReactElement } from 'react';

import { TRAINER_TEXTS } from '@/constants/trainerTexts';
import { useWalletHistory } from '@/hooks/useWalletHistory';

import styles from './WalletHistoryList.module.scss';

/** Points history: reason, signed amount (sign and number, not colour alone) and balance after. */
export function WalletHistoryList(): ReactElement {
  const wallet = useWalletHistory();

  return (
    <section className={styles.wallet} aria-labelledby="wallet-heading">
      <h2 id="wallet-heading" className={styles.heading}>
        {TRAINER_TEXTS.WALLET.HEADING}
      </h2>
      {wallet.history !== null && <p className={styles.balance}>{TRAINER_TEXTS.WALLET.BALANCE(wallet.history.balance)}</p>}
      {wallet.loading && wallet.rows.length === 0 && <p>{TRAINER_TEXTS.WALLET.LOADING}</p>}
      {!wallet.loading && wallet.rows.length === 0 && <p>{TRAINER_TEXTS.WALLET.EMPTY}</p>}
      <ul className={styles.list}>
        {wallet.rows.map((row) => (
          <li key={row.id} className={styles.row}>
            <span className={styles.reason}>{row.reasonText}</span>
            <span className={styles.amount} data-positive={row.positive}>
              {row.amountText}
            </span>
            <span className={styles.after}>{row.balanceText}</span>
          </li>
        ))}
      </ul>
    </section>
  );
}
