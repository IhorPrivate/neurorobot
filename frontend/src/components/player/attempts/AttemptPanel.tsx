import type { ReactElement } from 'react';

import { GameMap } from '@/components/map/GameMap';
import { PrimaryButton } from '@/components/layout/PrimaryButton';
import { CommandMessage } from '@/components/player/shell/CommandMessage';
import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import { useAttemptPanel } from '@/hooks/useAttemptPanel';

import styles from './AttemptPanel.module.scss';
import { AttemptResultCard } from './AttemptResultCard';
import { ScoringRules } from './ScoringRules';

/** The scored run: rules, the map driven by the server's steps, the start button and the result. */
export function AttemptPanel(): ReactElement {
  const view = useAttemptPanel();
  return (
    <section className={styles.panel} aria-label={T.ATTEMPT.TITLE}>
      {view.rules === null ? null : <ScoringRules {...view.rules} />}
      {view.map === null ? (
        <p className={styles.note}>{T.ATTEMPT.NO_LEVEL}</p>
      ) : (
        <GameMap
          scene={view.map.scene}
          state={view.map.state}
          avatar={view.map.avatar}
          robotState={view.map.robotState}
          title={view.map.title}
        />
      )}
      {view.stepLine === null ? null : (
        <p className={styles.step} aria-live="polite">
          {view.stepLine}
          {view.lastAction === null ? null : <span className={styles.action}> · {view.lastAction}</span>}
        </p>
      )}
      <PrimaryButton
        onClick={view.start.onClick}
        pending={view.start.pending}
        disabledReason={view.start.disabledReason}
      >
        {view.start.label}
      </PrimaryButton>
      <CommandMessage message={view.message} />
      {view.result === null ? null : <AttemptResultCard view={view.result} />}
    </section>
  );
}
