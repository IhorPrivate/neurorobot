import { type KeyboardEvent as ReactKeyboardEvent, type RefObject, useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react';
import { useNavigate } from 'react-router';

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
  /** Keys of the tablist: ArrowLeft / ArrowRight move between the tabs and never turn the deck. */
  onTabsKeyDown: (event: ReactKeyboardEvent<HTMLElement>) => void;
  /** Root of the full-screen layer: everything outside it is inert while the view is open. */
  layerRef: RefObject<HTMLDivElement | null>;
  /** The tab panel, the one scroll container: back at its top for every new slide and tab. */
  panelRef: RefObject<HTMLDivElement | null>;
}

/** Budget of every slide, in seconds, in deck order. */
const BUDGETS: readonly number[] = LESSON_GUIDE_SLIDES.map((slide) => slide.seconds);

/** The notes by slide id: a note is picked by the id of its slide, never by its place. */
const NOTES: Readonly<Partial<Record<string, LecturerNote>>> = GUIDE_NOTES_TEXTS.NOTES;

/** A note for a slide without one (none of the 13 slides). */
const NO_NOTE: LecturerNote = { SAY: [], ASK: [], SHOW: [] };

/** The two tabs in order. */
const TAB_IDS = ['notes', 'slide'] as const;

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
  const { index, onIndexChange, gestures } = useDeckNavigation(LESSON_GUIDE_SLIDES.length);
  const deck = useGuideDeck({ slides: LESSON_GUIDE_SLIDES, index, onIndexChange });
  const timer = useGuideTimer(BUDGETS, deck.number - 1);
  const [tab, setTab] = useState<'notes' | 'slide'>('notes');
  const navigate = useNavigate();
  const layerRef = useRef<HTMLDivElement | null>(null);
  const panelRef = useRef<HTMLDivElement | null>(null);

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
    const layer = layerRef.current;
    return layer === null ? undefined : inertBehind(layer);
  }, []);

  const slideId = deck.slide.id;
  useLayoutEffect(() => {
    if (panelRef.current !== null) panelRef.current.scrollTop = 0;
  }, [tab, slideId]);

  const onTabsKeyDown = useCallback(
    (event: ReactKeyboardEvent<HTMLElement>) => {
      if (event.altKey || event.ctrlKey || event.metaKey) return;
      if (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight') return;
      // The deck listens on window: the arrows of the tablist stop here.
      event.preventDefault();
      event.stopPropagation();
      const step = event.key === 'ArrowRight' ? 1 : -1;
      const next = (TAB_IDS.indexOf(tab) + step + TAB_IDS.length) % TAB_IDS.length;
      setTab(TAB_IDS[next] ?? 'notes');
      event.currentTarget.querySelectorAll<HTMLElement>('[role="tab"]')[next]?.focus();
    },
    [tab],
  );

  const tabs = useMemo<readonly LecturerTab[]>(
    () => [
      { id: 'notes', label: GUIDE_NOTES_TEXTS.VIEW.TAB_NOTES, selected: tab === 'notes', onSelect: () => { setTab('notes'); } },
      { id: 'slide', label: GUIDE_NOTES_TEXTS.VIEW.TAB_SLIDE, selected: tab === 'slide', onSelect: () => { setTab('slide'); } },
    ],
    [tab],
  );

  return {
    index,
    onIndexChange,
    gestures,
    deck,
    note: NOTES[slideId] ?? NO_NOTE,
    timer,
    tab,
    tabs,
    onTabsKeyDown,
    layerRef,
    panelRef,
  };
}
