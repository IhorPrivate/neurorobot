import type { ReactElement } from 'react';

import { GUIDE_LESSON_TEXTS } from '@/constants/guideLessonTexts';
import { LESSON_GUIDE_SLIDES } from '@/constants/guideLesson';
import type { DeckGestures } from '@/hooks/useDeckNavigation';

import { GuideDeck } from './GuideDeck';

/** Props of `LessonDeck`: a controlled index; `controls={false}` without `gestures` is the view-only deck of `/screen`. */
export interface LessonDeckProps {
  index: number;
  onIndexChange: (index: number) => void;
  gestures?: DeckGestures;
  controls?: boolean;
  exit?: { label: string; to: string };
}

/** The class deck of 13 slides for the projector; the one thing `/guide/lesson` and feature 24's `/screen` mount. */
export function LessonDeck(props: LessonDeckProps): ReactElement {
  return <GuideDeck slides={LESSON_GUIDE_SLIDES} variant="class" label={GUIDE_LESSON_TEXTS.DECK_LABEL} {...props} />;
}
