import type { ReactElement } from 'react';

import { QrCode } from '@/components/board/QrCode';
import { SCREEN_TEXTS } from '@/constants/screenTexts';

import styles from './ScreenLobby.module.scss';

/** Props of `ScreenLobby`. */
export interface ScreenLobbyProps {
  joinUrl: string;
  joinCode: string;
  headCount: number;
}

/** Lobby: QR code on one side, the join code and the head count on the other. */
export function ScreenLobby({ joinUrl, joinCode, headCount }: ScreenLobbyProps): ReactElement {
  return (
    <>
      <section className={styles.qr}>
        <QrCode value={joinUrl} label={SCREEN_TEXTS.QR_LABEL} size={360} />
      </section>
      <section className={styles.info}>
        <h2 className={styles.waiting}>{SCREEN_TEXTS.WAITING}</h2>
        <p className={styles.hint}>{SCREEN_TEXTS.JOIN_HINT}</p>
        <p className={styles.url}>{joinUrl}</p>
        <p className={styles.label}>{SCREEN_TEXTS.JOIN_CODE}</p>
        <p className={styles.code}>{joinCode}</p>
        <p className={styles.count}>{SCREEN_TEXTS.HEAD_COUNT(headCount)}</p>
      </section>
    </>
  );
}
