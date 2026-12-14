import type { ReactElement } from 'react';

import { GameMap } from '@/components/map/GameMap';
import { ReplayControls } from '@/components/map/ReplayControls';
import { NetworkGraph } from '@/components/network/NetworkGraph';
import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import type { ReplayViewerView } from '@/hooks/useReplayPage';

import { AttemptResultCard } from './AttemptResultCard';
import styles from './AttemptReplayViewer.module.scss';
import { StepDetails } from './StepDetails';

/** Props of `AttemptReplayViewer`. */
export interface AttemptReplayViewerProps {
  view: ReplayViewerView;
}

/** A recorded attempt: map at the chosen step, playback controls, step details and "show the math". */
export function AttemptReplayViewer({ view }: AttemptReplayViewerProps): ReactElement {
  const { map, controls, math } = view;
  return (
    <article className={styles.viewer}>
      <h1 className={styles.heading}>{view.heading}</h1>
      <p className={styles.model}>{view.modelLine}</p>
      <GameMap scene={map.scene} state={map.state} avatar={map.avatar} robotState={map.robotState} title={map.title} />
      <ReplayControls
        index={controls.index}
        total={controls.total}
        playing={controls.playing}
        onPlay={controls.onPlay}
        onPause={controls.onPause}
        onSeek={controls.onSeek}
      />
      <StepDetails step={view.step} />
      <button type="button" className={styles.math} aria-expanded={math.open} onClick={math.onToggle}>
        {math.toggleLabel}
      </button>
      {math.open && math.notice !== null ? <p className={styles.note}>{math.notice}</p> : null}
      {math.graph === null ? null : (
        <>
          <NetworkGraph
            architecture={math.graph.architecture}
            parameters={math.graph.parameters}
            trace={math.graph.trace}
            view="why"
            title={math.graph.title}
          />
          <h4 className={styles.subtitle}>{T.REPLAY.MATH_SCORES}</h4>
          <ul className={styles.scores}>
            {math.scores.map((score) => (
              <li key={score.key} data-chosen={score.chosen ? 'true' : undefined}>
                {score.title}: {score.value}
                {score.chosen ? ` (${T.REPLAY.CHOSEN})` : ''}
              </li>
            ))}
          </ul>
        </>
      )}
      <AttemptResultCard view={view.result} />
    </article>
  );
}
