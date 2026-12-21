import { describe, expect, it } from 'vitest';

import { guideTimerState, plannedUntilMs } from './guideTimer';

/** Budgets of three slides, in seconds: planned time up to slide 0 is 60 s, up to slide 1 is 120 s, up to slide 2 is 210 s. */
const BUDGETS = [60, 60, 90] as const;
const SECOND = 1000;

/** The state on slide 1 (budget 60 s, plan up to it 120 s) with the given times in ms. */
const onSlideOne = (elapsedMs: number, slideElapsedMs: number, started = true) =>
  guideTimerState({ started, elapsedMs, slideElapsedMs, budgetsSeconds: BUDGETS, index: 1 });

describe('guide timer arithmetic', () => {
  // Red when: the sum stops at `index` exclusive or runs to the end of the list; `started` is ignored; `>=` replaces `>` (exactly on the budget or the plan
  // would be over); or the two checks swap places (behind and slide-over at once would read `slide-over`).
  it('L05 plannedUntilMs sums the budgets up to the slide; the state is idle, on-time, slide-over or behind, and exactly equal is not over', () => {
    expect(plannedUntilMs(BUDGETS, 1)).toBe(120_000);
    expect(plannedUntilMs(BUDGETS, 0)).toBe(60_000);
    expect(plannedUntilMs(BUDGETS, 2)).toBe(210_000);

    expect(onSlideOne(0, 0, false)).toBe('idle');
    expect(onSlideOne(999 * SECOND, 999 * SECOND, false)).toBe('idle');

    expect(onSlideOne(90 * SECOND, 30 * SECOND)).toBe('on-time');
    expect(onSlideOne(120 * SECOND, 60 * SECOND)).toBe('on-time');
    expect(onSlideOne(120 * SECOND + 1, 60 * SECOND)).toBe('behind');
    expect(onSlideOne(100 * SECOND, 60 * SECOND + 1)).toBe('slide-over');

    expect(onSlideOne(100 * SECOND, 61 * SECOND)).toBe('slide-over');
    expect(onSlideOne(121 * SECOND, 61 * SECOND)).toBe('behind');
    expect(onSlideOne(121 * SECOND, 10 * SECOND)).toBe('behind');
  });
});
