import { useEffect, useMemo, useState } from 'react';
import { useNavigate } from 'react-router';

import { GUIDE_NOTES_TEXTS } from '@/constants/guideNotesTexts';
import { LESSON_GUIDE_SLIDES } from '@/constants/guideLesson';
import { ROUTES } from '@/constants/routes';
import { clampedItem } from '@/utils/guideDeck';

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

/** The notes in deck order (the order of `LESSON_GUIDE_SLIDES`), so a note is picked by the slide's index. */
const N = GUIDE_NOTES_TEXTS.NOTES;
const NOTES: readonly [LecturerNote, ...LecturerNote[]] = [
  N.hello, N.join, N.loop, N.sensors, N.network, N.weights, N.architect, N.run, N.score, N.training, N.trainer, N.rating, N.go,
];

/** Test id, and selector, of the root of the lecturer's view (`LecturerGuide`). */
const LAYER = '[data-testid="guide-lecturer"]';

/**
 * Makes everything outside the full-screen layer inert (the admin frame's header and banner behind it), so Tab never
 * stops on what cannot be seen; returns the undo, which puts back each element's own `inert`.
 */
function inertBehind(layer: Element): () => void {
  const changed: Array<{ element: Element; was: boolean }> = [];
  for (let parent = layer.parentElement; parent !== null; parent = parent.parentElement) {
    for (const child of parent.children) {
      if (child.contains(layer)) continue;
      changed.push({ element: child, was: child.hasAttribute('inert') });
      child.setAttribute('inert', '');
    }
  }
  return () => {
    for (const { element, was } of changed) element.toggleAttribute('inert', was);
  };
}

/** Targets where Escape belongs to the control, not to the view. */
const TYPING = 'input, textarea, select, [contenteditable]';

/**
 * The lecturer's view of the class deck: navigation by `#n`, keys and swipes, the slide, its note, the stopwatch and
 * the two tabs (notes by default); Escape leads back to the teacher's panel, as the exit link does.
 */
export function useLecturerGuide(): UseLecturerGuideResult {
  const { index, onIndexChange, gestures } = useDeckNavigation(LESSON_GUIDE_SLIDES.length, ROUTES.ADMIN);
  const deck = useGuideDeck({ slides: LESSON_GUIDE_SLIDES, index, onIndexChange });
  const timer = useGuideTimer(BUDGETS, deck.number - 1);
  const [tab, setTab] = useState<'notes' | 'slide'>('notes');
  const navigate = useNavigate();

  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent): void => {
      if (event.key !== 'Escape' || event.defaultPrevented) return;
      if (event.target instanceof Element && event.target.closest(TYPING) !== null) return;
      void navigate(ROUTES.ADMIN);
    };
    window.addEventListener('keydown', onKeyDown);
    return () => {
      window.removeEventListener('keydown', onKeyDown);
    };
  }, [navigate]);

  useEffect(() => {
    const layer = document.querySelector(LAYER);
    return layer === null ? undefined : inertBehind(layer);
  }, []);

  const tabs = useMemo<readonly LecturerTab[]>(
    () => [
      { id: 'notes', label: GUIDE_NOTES_TEXTS.VIEW.TAB_NOTES, selected: tab === 'notes', onSelect: () => { setTab('notes'); } },
      { id: 'slide', label: GUIDE_NOTES_TEXTS.VIEW.TAB_SLIDE, selected: tab === 'slide', onSelect: () => { setTab('slide'); } },
    ],
    [tab],
  );

  return { index, onIndexChange, gestures, deck, note: clampedItem(NOTES, deck.number - 1).item, timer, tab, tabs };
}
