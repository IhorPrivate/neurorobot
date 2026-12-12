import type { ReactElement } from 'react';
import { Link } from 'react-router';

import { ScoreBadge } from '@/components/board/ScoreBadge';
import { NetworkGraph } from '@/components/network/NetworkGraph';
import { SHELL_TEXTS } from '@/constants/playerTexts';
import { ROUTES } from '@/constants/routes';
import { UI_TEXTS } from '@/constants/uiTexts';
import { useWaiting } from '@/hooks/useWaiting';

import styles from './WaitingView.module.scss';

const TEXTS = SHELL_TEXTS.WAITING;

/** After "I finished the level": the best result, the network read-only and what to do next. */
export function WaitingView(): ReactElement {
  const vm = useWaiting();
  return (
    <section className={styles.waiting} aria-labelledby="waiting-heading">
      <h2 id="waiting-heading" className={styles.heading}>
        {TEXTS.HEADING}
      </h2>
      <p className={styles.wait}>{TEXTS.WAIT}</p>
      <h3 className={styles.sub}>{`${TEXTS.BEST}: ${vm.stageTitle}`}</h3>
      {vm.best === null ? (
        <p className={styles.help}>{TEXTS.NO_BEST}</p>
      ) : (
        <div className={styles.scores}>
          <ScoreBadge value={vm.best.combined} label={UI_TEXTS.BOARD.OVERALL} size="l" />
          <ScoreBadge value={vm.best.quality} label={UI_TEXTS.BOARD.QUALITY} />
          <ScoreBadge value={vm.best.speed} label={UI_TEXTS.BOARD.SPEED} />
        </div>
      )}
      {vm.model === null ? null : (
        <>
          <h3 className={styles.sub}>{TEXTS.NETWORK}</h3>
          <NetworkGraph architecture={vm.model.architecture} parameters={vm.model.parameters} title={TEXTS.NETWORK} />
        </>
      )}
      <p className={styles.help}>{TEXTS.HELP}</p>
      <Link className={styles.link} to={ROUTES.PLAYER_HISTORY}>
        {TEXTS.HISTORY_LINK}
      </Link>
    </section>
  );
}
