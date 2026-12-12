import type { ReactElement } from 'react';

import { ModelVersionList } from './ModelVersionList';
import { ShopPanel } from './ShopPanel';
import { WalletHistoryList } from './WalletHistoryList';
import { WeightLab } from './WeightLab';
import styles from './TrainerPanel.module.scss';

/** Level 2 "Trainer": weight lab, sensor shop, model versions and the wallet history. */
export function TrainerPanel(): ReactElement {
  return (
    <div className={styles.panel}>
      <WeightLab />
      <ShopPanel />
      <ModelVersionList />
      <WalletHistoryList />
    </div>
  );
}
