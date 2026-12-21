/** Pure arithmetic of the lecturer's presentation timer (feature 23). */

/** Where the lecturer stands against the plan. */
export type GuideTimerState = 'idle' | 'on-time' | 'slide-over' | 'behind';

/** Milliseconds in a second. */
const SECOND_MS = 1000;

/**
 * Planned time up to the end of a slide: the budgets of slides `0..index`, in ms.
 *
 * @param budgetsSeconds - budget of every slide, in seconds
 * @param index - the current slide; past the end counts every slide, below 0 none
 */
export function plannedUntilMs(budgetsSeconds: readonly number[], index: number): number {
  return budgetsSeconds.reduce((total, seconds, i) => (i <= index ? total + seconds : total), 0) * SECOND_MS;
}

/**
 * Budget of one slide, in ms.
 *
 * @param budgetsSeconds - budget of every slide, in seconds
 * @param index - the slide; outside the list 0
 */
export function slideBudgetMs(budgetsSeconds: readonly number[], index: number): number {
  return (budgetsSeconds[index] ?? 0) * SECOND_MS;
}

/**
 * State of the timer: not started is `idle`; past the plan up to this slide is `behind`; past the slide's own budget is
 * `slide-over`; otherwise `on-time`.
 *
 * @param input - whether it was started, total and slide time in ms, the budgets and the current slide
 */
export function guideTimerState(input: {
  started: boolean;
  elapsedMs: number;
  slideElapsedMs: number;
  budgetsSeconds: readonly number[];
  index: number;
}): GuideTimerState {
  const { started, elapsedMs, slideElapsedMs, budgetsSeconds, index } = input;
  if (!started) return 'idle';
  if (elapsedMs > plannedUntilMs(budgetsSeconds, index)) return 'behind';
  if (slideElapsedMs > slideBudgetMs(budgetsSeconds, index)) return 'slide-over';
  return 'on-time';
}
