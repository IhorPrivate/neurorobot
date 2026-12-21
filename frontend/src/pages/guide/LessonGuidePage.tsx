import type { ReactElement } from 'react';

import { LessonDeck } from '@/components/guide/LessonDeck';
import { GUIDE_LESSON_TEXTS } from '@/constants/guideLessonTexts';
import { LESSON_GUIDE_SLIDES } from '@/constants/guideLesson';
import { ROUTES } from '@/constants/routes';
import { useDeckNavigation } from '@/hooks/useDeckNavigation';

/** `/guide/lesson`: the class deck for the projector, navigated by `#n`, keys and swipes; its exit leads back to the teacher's panel. */
export function LessonGuidePage(): ReactElement {
  const deck = useDeckNavigation(LESSON_GUIDE_SLIDES.length, ROUTES.ADMIN);
  return (
    <LessonDeck
      index={deck.index}
      onIndexChange={deck.onIndexChange}
      gestures={deck.gestures}
      exit={{ label: GUIDE_LESSON_TEXTS.EXIT, to: deck.exitTo }}
    />
  );
}
