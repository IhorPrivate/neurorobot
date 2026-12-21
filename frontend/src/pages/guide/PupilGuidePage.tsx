import type { ReactElement } from 'react';

import { GuideDeck } from '@/components/guide/GuideDeck';
import { PUPIL_GUIDE_SLIDES } from '@/constants/guidePupil';
import { GUIDE_PUPIL_TEXTS as T } from '@/constants/guidePupilTexts';
import { ROUTES } from '@/constants/routes';
import { useDeckNavigation } from '@/hooks/useDeckNavigation';

/** `/guide`: the pupil's six-screen guide on the phone; the exit leads back to the join page or the lobby. */
export function PupilGuidePage(): ReactElement {
  const deck = useDeckNavigation(PUPIL_GUIDE_SLIDES.length, ROUTES.PLAYER_JOIN);
  return (
    <GuideDeck
      slides={PUPIL_GUIDE_SLIDES}
      index={deck.index}
      onIndexChange={deck.onIndexChange}
      gestures={deck.gestures}
      variant="phone"
      label={T.DECK_LABEL}
      exit={{ label: T.EXIT, to: deck.exitTo }}
      finish={{ label: T.FINISH, to: deck.exitTo }}
    />
  );
}
