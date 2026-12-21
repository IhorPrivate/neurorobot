import { GUIDE_TEXTS } from '@/constants/guideTexts';
import type { GuideSlide, GuideSlides } from '@/types/guide';

/** View model of a controlled deck: the current slide, its position and the two steps. */
export interface GuideDeckView {
  slide: GuideSlide;
  number: number;
  count: number;
  positionText: string;
  positionLabel: string;
  hasPrev: boolean;
  hasNext: boolean;
  onPrev: () => void;
  onNext: () => void;
}

/**
 * View model of `GuideDeck`; keeps no index of its own, an out-of-range index shows the nearest slide.
 *
 * @param input - the slides, the index and the change callback of the owner
 */
export function useGuideDeck(input: {
  slides: GuideSlides;
  index: number;
  onIndexChange: (index: number) => void;
}): GuideDeckView {
  const { slides, onIndexChange } = input;
  const count = slides.length;
  const index = Number.isInteger(input.index) ? Math.max(0, Math.min(input.index, count - 1)) : 0;
  const number = index + 1;
  const hasPrev = index > 0;
  const hasNext = index < count - 1;
  return {
    slide: slides[index] ?? slides[0],
    number,
    count,
    positionText: `${String(number)} / ${String(count)}`,
    positionLabel: GUIDE_TEXTS.DECK.POSITION(number, count),
    hasPrev,
    hasNext,
    onPrev: () => {
      if (hasPrev) onIndexChange(index - 1);
    },
    onNext: () => {
      if (hasNext) onIndexChange(index + 1);
    },
  };
}
