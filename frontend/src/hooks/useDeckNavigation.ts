import { type PointerEvent, useCallback, useEffect, useLayoutEffect, useRef } from 'react';
import { useLocation, useNavigate } from 'react-router';

import { ROUTES } from '@/constants/routes';
import { clampIndex, guideExitPath, keyStep, slideIndexOfHash, swipeStep } from '@/utils/guideDeck';

/** Pointer handlers that turn a horizontal swipe into a slide step; spread on the deck root. */
export interface DeckGestures {
  onPointerDown: (e: PointerEvent<HTMLElement>) => void;
  onPointerUp: (e: PointerEvent<HTMLElement>) => void;
  onPointerCancel: () => void;
}

/** Local navigation of a standalone deck: the index lives in the URL fragment. */
export interface DeckNavigation {
  index: number;
  onIndexChange: (index: number) => void;
  gestures: DeckGestures;
  exitTo: string;
}

/** Targets where keys belong to the control, not to the deck. */
const TYPING = 'input, textarea, select, [contenteditable]';
/** Targets where Space presses the control. */
const PRESSABLE = 'button, a';
/** Controls where a pointer belongs to the control: a drag that starts on one never turns the slide. */
const CONTROLS = 'button, a, input, textarea, select, [contenteditable], [role="slider"]';

/** True when the deck must leave this key event to its target. */
function ignoresKey(event: KeyboardEvent): boolean {
  if (event.altKey || event.ctrlKey || event.metaKey) return true;
  const target = event.target instanceof Element ? event.target : null;
  if (target === null) return false;
  if (target.closest(TYPING) !== null) return true;
  return event.key === ' ' && target.closest(PRESSABLE) !== null;
}

/**
 * Navigation of a standalone deck: index from `#<n>`, replace-navigation that keeps search and state, keys and swipes.
 *
 * @param count - number of slides
 * @param exitFallback - exit path when the page was not opened by a guide entry link; default `ROUTES.ROOT`
 */
export function useDeckNavigation(count: number, exitFallback: string = ROUTES.ROOT): DeckNavigation {
  const location = useLocation();
  const navigate = useNavigate();
  const index = slideIndexOfHash(location.hash, count);
  const { pathname, search } = location;
  const state: unknown = location.state;

  // The index of the last navigation, ahead of the render: keys and swipes that come before the re-render step from it, not from a stale `index`.
  const latest = useRef(index);
  // Written in the commit: a passive effect comes after the paint and would put the older index back over a key pressed in between.
  useLayoutEffect(() => {
    latest.current = index;
  }, [index]);

  const onIndexChange = useCallback(
    (next: number) => {
      const target = clampIndex(next, count);
      if (target === latest.current) return;
      latest.current = target;
      void navigate({ pathname, search, hash: `#${String(target + 1)}` }, { replace: true, state });
    },
    [count, navigate, pathname, search, state],
  );

  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent): void => {
      if (ignoresKey(event)) return;
      const step = keyStep(event.key);
      if (step === null) return;
      event.preventDefault();
      if (step === 'first') onIndexChange(0);
      else if (step === 'last') onIndexChange(count - 1);
      else onIndexChange(latest.current + step);
    };
    window.addEventListener('keydown', onKeyDown);
    return () => {
      window.removeEventListener('keydown', onKeyDown);
    };
  }, [count, onIndexChange]);

  const start = useRef<{ x: number; y: number } | null>(null);
  const onPointerDown = useCallback((e: PointerEvent<HTMLElement>) => {
    const onControl = e.target instanceof Element && e.target.closest(CONTROLS) !== null;
    start.current = onControl ? null : { x: e.clientX, y: e.clientY };
  }, []);
  const onPointerUp = useCallback(
    (e: PointerEvent<HTMLElement>) => {
      const from = start.current;
      start.current = null;
      if (from === null) return;
      const step = swipeStep(e.clientX - from.x, e.clientY - from.y);
      if (step !== 0) onIndexChange(latest.current + step);
    },
    [onIndexChange],
  );
  const onPointerCancel = useCallback(() => {
    start.current = null;
  }, []);

  return {
    index,
    onIndexChange,
    gestures: { onPointerDown, onPointerUp, onPointerCancel },
    exitTo: guideExitPath(state, exitFallback),
  };
}
