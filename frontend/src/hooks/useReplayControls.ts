import type { ChangeEvent } from 'react';

import { UI_TEXTS } from '@/constants/uiTexts';
import { clampIndex } from '@/utils/replay';

/** Input of `useReplayControls`: the props of `ReplayControls`. */
export interface UseReplayControlsInput {
  index: number;
  total: number;
  playing: boolean;
  disabled: boolean;
  onPlay: () => void;
  onPause: () => void;
  onSeek: (index: number) => void;
}

/** View model of `ReplayControls`. */
export interface ReplayControlsView {
  /** `Початок` at index 0, otherwise `Крок k з n`. */
  position: string;
  toggleLabel: string;
  index: number;
  max: number;
  prevDisabled: boolean;
  nextDisabled: boolean;
  /** True when the slider and the buttons cannot be used (disabled, or no steps). */
  inactive: boolean;
  onToggle: () => void;
  onPrev: () => void;
  onNext: () => void;
  onSlide: (event: ChangeEvent<HTMLInputElement>) => void;
}

/**
 * Labels, limits and ready handlers of the replay bar.
 *
 * @param input - position, length, playing flag and callbacks
 * @returns the view model; handlers never move outside `0..total`
 */
export function useReplayControls(input: UseReplayControlsInput): ReplayControlsView {
  const { total, playing, disabled, onPlay, onPause, onSeek } = input;
  const index = clampIndex(input.index, total);
  const inactive = disabled || total === 0;
  return {
    position: index === 0 ? UI_TEXTS.REPLAY.INITIAL : UI_TEXTS.REPLAY.STEP(index, total),
    toggleLabel: playing ? UI_TEXTS.REPLAY.PAUSE : UI_TEXTS.REPLAY.PLAY,
    index,
    max: total,
    prevDisabled: inactive || index <= 0,
    nextDisabled: inactive || index >= total,
    inactive,
    onToggle: playing ? onPause : onPlay,
    onPrev: () => {
      onSeek(clampIndex(index - 1, total));
    },
    onNext: () => {
      onSeek(clampIndex(index + 1, total));
    },
    onSlide: (event) => {
      onSeek(clampIndex(Number(event.currentTarget.value), total));
    },
  };
}
