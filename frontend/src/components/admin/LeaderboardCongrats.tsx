import type { ReactElement } from 'react';

import { useLeaderboardChart } from '@/hooks/useLeaderboardChart';
import type { LeaderboardView } from '@/types';

import styles from './LeaderboardCongrats.module.scss';

/** Confetti pieces; position, colour and timing of each come from its index in the stylesheet. */
const PIECES = Array.from({ length: 24 }, (_, i) => i);

/** Props of `LeaderboardCongrats`. */
export interface LeaderboardCongratsProps {
  board: LeaderboardView;
}

/** Congratulations to the first three places with falling confetti; nothing until the board is final. */
export function LeaderboardCongrats({ board }: LeaderboardCongratsProps): ReactElement | null {
  const { congrats } = useLeaderboardChart(board);
  if (congrats === null) return null;
  return (
    <section className={styles.congrats} role="status" aria-label={congrats.title}>
      <div className={styles.confetti} aria-hidden="true">
        {PIECES.map((i) => (
          <span key={i} className={styles.piece} />
        ))}
      </div>
      <h2 className={styles.title}>{congrats.title}</h2>
      <ol className={styles.winners}>
        {congrats.winners.map((winner) => (
          <li key={winner.key} className={styles.winner}>
            <span className={styles.place}>{winner.place}</span>
            <span className={styles.alias}>{winner.alias}</span>
            <span className={styles.robot}>{winner.robotName}</span>
          </li>
        ))}
      </ol>
    </section>
  );
}
