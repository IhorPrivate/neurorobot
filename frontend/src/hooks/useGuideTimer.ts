import { useCallback, useEffect, useState } from 'react';

import { TIMER_TICK_MS } from '@/constants/admin';
import { GUIDE_NOTES_TEXTS } from '@/constants/guideNotesTexts';
import { formatClock } from '@/utils/lessonClock';
import { type GuideTimerState, guideTimerState, plannedUntilMs, slideBudgetMs } from '@/utils/guideTimer';

/** View model of the lecturer's stopwatch: total and slide time against their budgets, the state and the two buttons. */
export interface GuideTimerView {
  running: boolean;
  elapsed: string;
  planned: string;
  slideElapsed: string;
  slideBudget: string;
  state: GuideTimerState;
  stateText: string;
  toggleLabel: string;
  onToggle: () => void;
  onReset: () => void;
}

/** Text of each state. */
const STATE_TEXT: Readonly<Record<GuideTimerState, string>> = {
  idle: GUIDE_NOTES_TEXTS.TIMER.IDLE,
  'on-time': GUIDE_NOTES_TEXTS.TIMER.ON_TIME,
  'slide-over': GUIDE_NOTES_TEXTS.TIMER.SLIDE_OVER,
  behind: GUIDE_NOTES_TEXTS.TIMER.BEHIND,
};

/**
 * Clock of the stopwatch: time kept before the last start, the last start (null while stopped), the last reading, and
 * the slide the slide time belongs to with the total time when it was shown.
 */
interface Clock {
  keptMs: number;
  startedAt: number | null;
  now: number;
  slideIndex: number;
  slideAtMs: number;
}

/** Total time of the clock at `at`. */
function elapsedAt(clock: Clock, at: number): number {
  return clock.keptMs + (clock.startedAt === null ? 0 : Math.max(0, at - clock.startedAt));
}

/**
 * The lecturer's stopwatch: stopped at `0:00` until started; read again every `TIMER_TICK_MS` while running; the slide
 * time restarts whenever `index` changes and grows only while running.
 *
 * @param budgetsSeconds - budget of every slide, in seconds
 * @param index - the current slide
 */
export function useGuideTimer(budgetsSeconds: readonly number[], index: number): GuideTimerView {
  const [clock, setClock] = useState<Clock>(() => ({ keptMs: 0, startedAt: null, now: Date.now(), slideIndex: index, slideAtMs: 0 }));
  const running = clock.startedAt !== null;
  const elapsedMs = elapsedAt(clock, clock.now);
  const slideElapsedMs = clock.slideIndex === index ? Math.max(0, elapsedMs - clock.slideAtMs) : 0;

  useEffect(() => {
    // A new slide starts when it is shown, not at the last tick: read the clock again right after the change and mark
    // the slide at that reading (the slide time reads 0 until then).
    const mark = setTimeout(() => {
      const at = Date.now();
      setClock((c) => ({ ...c, now: at, slideIndex: index, slideAtMs: elapsedAt(c, at) }));
    }, 0);
    return () => {
      clearTimeout(mark);
    };
  }, [index]);

  useEffect(() => {
    if (!running) return;
    const timer = setInterval(() => {
      setClock((c) => ({ ...c, now: Date.now() }));
    }, TIMER_TICK_MS);
    return () => {
      clearInterval(timer);
    };
  }, [running]);

  const onToggle = useCallback(() => {
    const at = Date.now();
    setClock((c) =>
      c.startedAt === null
        ? { ...c, startedAt: at, now: at }
        : { ...c, keptMs: c.keptMs + Math.max(0, at - c.startedAt), startedAt: null, now: at },
    );
  }, []);

  const onReset = useCallback(() => {
    setClock({ keptMs: 0, startedAt: null, now: Date.now(), slideIndex: index, slideAtMs: 0 });
  }, [index]);

  const state = guideTimerState({ started: running || elapsedMs > 0, elapsedMs, slideElapsedMs, budgetsSeconds, index });
  return {
    running,
    elapsed: formatClock(elapsedMs),
    planned: formatClock(plannedUntilMs(budgetsSeconds, budgetsSeconds.length - 1)),
    slideElapsed: formatClock(slideElapsedMs),
    slideBudget: formatClock(slideBudgetMs(budgetsSeconds, index)),
    state,
    stateText: STATE_TEXT[state],
    toggleLabel: running ? GUIDE_NOTES_TEXTS.TIMER.PAUSE : GUIDE_NOTES_TEXTS.TIMER.START,
    onToggle,
    onReset,
  };
}
