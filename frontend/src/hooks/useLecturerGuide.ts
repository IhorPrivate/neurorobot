import { useMemo, useState } from 'react';

import { GUIDE_NOTES_TEXTS } from '@/constants/guideNotesTexts';
import { LESSON_GUIDE_SLIDES } from '@/constants/guideLesson';
import { ROUTES } from '@/constants/routes';

import { type DeckGestures, useDeckNavigation } from './useDeckNavigation';
import { type GuideDeckView, useGuideDeck } from './useGuideDeck';
import { type GuideTimerView, useGuideTimer } from './useGuideTimer';

/** The lecturer's note of one slide: what to say, what to ask the class, what to show. */
export interface LecturerNote {
  SAY: readonly string[];
  ASK: readonly string[];
  SHOW: readonly string[];
}

/** One tab of the lecturer's view, ready to bind. */
export interface LecturerTab {
  id: 'notes' | 'slide';
  label: string;
  selected: boolean;
  onSelect: () => void;
}

/** View model of `/admin/guide`; `index` and `onIndexChange` are the seam of feature 24's projector remote. */
export interface UseLecturerGuideResult {
  index: number;
  onIndexChange: (index: number) => void;
  gestures: DeckGestures;
  deck: GuideDeckView;
  note: LecturerNote;
  timer: GuideTimerView;
  tab: 'notes' | 'slide';
  tabs: readonly LecturerTab[];
}

/** Budget of every slide, in seconds, in deck order. */
const BUDGETS: readonly number[] = LESSON_GUIDE_SLIDES.map((slide) => slide.seconds);

/** The notes by slide id. */
const NOTES: Readonly<Partial<Record<string, LecturerNote>>> = GUIDE_NOTES_TEXTS.NOTES;

/** Note of a slide without one (never for the 13 slides of the deck). */
const NO_NOTE: LecturerNote = { SAY: [], ASK: [], SHOW: [] };

/**
 * The lecturer's view of the class deck: navigation by `#n`, keys and swipes, the slide, its note, the stopwatch and
 * the two tabs (notes by default).
 */
export function useLecturerGuide(): UseLecturerGuideResult {
  const { index, onIndexChange, gestures } = useDeckNavigation(LESSON_GUIDE_SLIDES.length, ROUTES.ADMIN);
  const deck = useGuideDeck({ slides: LESSON_GUIDE_SLIDES, index, onIndexChange });
  const timer = useGuideTimer(BUDGETS, deck.number - 1);
  const [tab, setTab] = useState<'notes' | 'slide'>('notes');

  const tabs = useMemo<readonly LecturerTab[]>(
    () => [
      { id: 'notes', label: GUIDE_NOTES_TEXTS.VIEW.TAB_NOTES, selected: tab === 'notes', onSelect: () => { setTab('notes'); } },
      { id: 'slide', label: GUIDE_NOTES_TEXTS.VIEW.TAB_SLIDE, selected: tab === 'slide', onSelect: () => { setTab('slide'); } },
    ],
    [tab],
  );

  return { index, onIndexChange, gestures, deck, note: NOTES[deck.slide.id] ?? NO_NOTE, timer, tab, tabs };
}
