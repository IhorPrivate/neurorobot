import type { ReactElement } from 'react';

import { GameMap } from '@/components/map/GameMap';
import { ReplayControls } from '@/components/map/ReplayControls';
import type { InspectorControlsView, InspectorMapView } from '@/hooks/useInspectorPage';

import styles from './InspectorReplay.module.scss';

/** Props of `InspectorReplay`. */
export interface InspectorReplayProps {
  map: InspectorMapView;
  /** Present for a recorded replay; absent for the live attempt. */
  controls?: InspectorControlsView;
}

/** One map of the inspector: a recorded replay with its controls, or the running attempt. */
export function InspectorReplay({ map, controls }: InspectorReplayProps): ReactElement {
  return (
    <section className={styles.section} aria-label={map.title}>
      <h2 className={styles.title}>{map.title}</h2>
      {map.note === null ? null : <p className={styles.note}>{map.note}</p>}
      <GameMap scene={map.scene} state={map.state} avatar={map.avatar} title={map.mapTitle} />
      {controls === undefined ? null : (
        <ReplayControls
          index={controls.index}
          total={controls.total}
          playing={controls.playing}
          onPlay={controls.onPlay}
          onPause={controls.onPause}
          onSeek={controls.onSeek}
        />
      )}
    </section>
  );
}
