import type { ReactElement } from 'react';

import { QrCode } from '@/components/board/QrCode';
import { PrimaryButton } from '@/components/layout/PrimaryButton';
import { ADMIN_TEXTS } from '@/constants/adminTexts';
import type { JoinView } from '@/hooks/useSessionPanel';

import styles from './JoinPanel.module.scss';

/** How pupils and the projector join: session code, QR code and link for pupils, the once-shown projector link. */
export function JoinPanel({ code, joinUrl, screenUrl, onHideScreen, rotate }: JoinView): ReactElement {
  const T = ADMIN_TEXTS.JOIN;
  return (
    <section className={styles.panel} aria-label={T.GROUP}>
      <p className={styles.code}>
        <span className={styles.label}>{ADMIN_TEXTS.PANEL.CODE}</span> <strong>{code}</strong>
      </p>
      <QrCode value={joinUrl} label={T.QR_LABEL} size={200} />
      <p className={styles.link}>
        <span className={styles.label}>{T.STUDENT_LINK}</span>{' '}
        <a href={joinUrl}>{joinUrl}</a>
      </p>
      {screenUrl === null ? null : (
        <div className={styles.screen}>
          <p className={styles.link}>
            <span className={styles.label}>{T.SCREEN_LINK}</span>{' '}
            <a href={screenUrl} target="_blank" rel="noreferrer">
              {screenUrl}
            </a>
          </p>
          <PrimaryButton variant="secondary" onClick={onHideScreen}>
            {T.HIDE}
          </PrimaryButton>
        </div>
      )}
      <PrimaryButton variant={rotate.variant} disabledReason={rotate.disabledReason} onClick={rotate.onClick}>
        {rotate.label}
      </PrimaryButton>
    </section>
  );
}
