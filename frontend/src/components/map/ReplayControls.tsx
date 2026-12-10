import { UI_TEXTS } from '@/constants/uiTexts';
import { useReplayControls } from '@/hooks/useReplayControls';

import styles from './ReplayControls.module.scss';

/** Props of `ReplayControls`; they match `useReplayPlayer` plus `total`. */
export interface ReplayControlsProps {
  /** 0 is the initial state, k the state after step k. */
  index: number;
  total: number;
  playing: boolean;
  disabled?: boolean;
  onPlay: () => void;
  onPause: () => void;
  onSeek: (index: number) => void;
}

/** Play or pause, previous and next step, and a slider over the steps of a replay. */
export function ReplayControls({ index, total, playing, disabled = false, onPlay, onPause, onSeek }: ReplayControlsProps) {
  const view = useReplayControls({ index, total, playing, disabled, onPlay, onPause, onSeek });
  return (
    <div className={styles.controls} role="group" aria-label={UI_TEXTS.REPLAY.CONTROLS}>
      <div className={styles.buttons}>
        <button type="button" className={styles.button} onClick={view.onPrev} disabled={view.prevDisabled}>
          <span aria-hidden="true">◀</span>
          <span className={styles.text}>{UI_TEXTS.REPLAY.PREV}</span>
        </button>
        <button type="button" className={styles.button} data-primary="true" onClick={view.onToggle} disabled={view.inactive}>
          <span aria-hidden="true">{playing ? '❚❚' : '▶'}</span>
          <span className={styles.text}>{view.toggleLabel}</span>
        </button>
        <button type="button" className={styles.button} onClick={view.onNext} disabled={view.nextDisabled}>
          <span aria-hidden="true">▶</span>
          <span className={styles.text}>{UI_TEXTS.REPLAY.NEXT}</span>
        </button>
      </div>
      <input
        className={styles.slider}
        type="range"
        min={0}
        max={view.max}
        step={1}
        value={view.index}
        onChange={view.onSlide}
        disabled={view.inactive}
        aria-label={view.position}
        aria-valuetext={view.position}
      />
      <p className={styles.position} aria-live="polite">
        {view.position}
      </p>
    </div>
  );
}
