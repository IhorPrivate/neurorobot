import type { ReactElement } from 'react';

import { GameMap } from '@/components/map/GameMap';
import { MapSwitcher } from '@/components/map/MapSwitcher';
import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import { useAttemptPanel } from '@/hooks/useAttemptPanel';

import styles from './AttemptPanel.module.scss';
import { AttemptResultCard } from './AttemptResultCard';
import { ScoringRules } from './ScoringRules';

/** The scored run: rules, the map driven by the server's steps and the result (start: `AttemptStartAction`). */
export function AttemptPanel(): ReactElement {
  const view = useAttemptPanel();
  return (
    <section className={styles.panel} aria-label={T.ATTEMPT.TITLE}>
      {view.hint === null ? null : (
        <p className={styles.hint} data-testid="level-hint">
          {view.hint}
        </p>
      )}
      {view.rules === null ? null : <ScoringRules {...view.rules} />}
      {view.map === null ? (
        <p className={styles.note}>{T.ATTEMPT.NO_LEVEL}</p>
      ) : (
        <>
          {view.map.maps === null ? null : <MapSwitcher {...view.map.maps} />}
          {view.map.maps === null ? null : (
            <p className={styles.note} role="status" data-testid="map-note">
              {view.map.note}
            </p>
          )}
          <GameMap
            scene={view.map.scene}
            state={view.map.state}
            avatar={view.map.avatar}
            robotState={view.map.robotState}
            title={view.map.title}
            map={view.map.mapNo}
          />
        </>
      )}
      {view.stepLine === null ? null : (
        <p className={styles.step}>
          {view.stepLine}
          {view.lastAction === null ? null : <span className={styles.action}> · {view.lastAction}</span>}
        </p>
      )}
      {/* One polite region announces the result, not every step (R1-13). */}
      <div aria-live="polite">{view.result === null ? null : <AttemptResultCard view={view.result} />}</div>
    </section>
  );
}
