import type { ReactElement } from 'react';

import { NETWORK_TEXTS } from '@/constants/networkTexts';
import type { ConnectionBannerProps } from '@/types/network';
import { bannerState } from '@/utils/syncRules';

import styles from './ConnectionBanner.module.scss';

/** Strip that tells the player the connection is lost or being restored; nothing when all is well. */
export function ConnectionBanner({ status, syncing, onRetry }: ConnectionBannerProps): ReactElement | null {
  const banner = bannerState(status, syncing);
  if (banner === null) return null;

  return (
    <div className={styles.banner} role="status" aria-live="polite" data-status={status}>
      <span>{banner.text}</span>
      {banner.retry && onRetry && (
        <button type="button" className={styles.retry} onClick={onRetry}>
          {NETWORK_TEXTS.RETRY}
        </button>
      )}
    </div>
  );
}
