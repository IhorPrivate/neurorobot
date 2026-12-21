import { act, renderHook } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { TIMER_TICK_MS } from '@/constants/admin';
import { LESSON_GUIDE_SECONDS, LESSON_GUIDE_SLIDES } from '@/constants/guideLesson';
import { GUIDE_NOTES_TEXTS } from '@/constants/guideNotesTexts';
import { formatClock } from '@/utils/lessonClock';

import { useGuideTimer } from './useGuideTimer';

const BUDGETS = LESSON_GUIDE_SLIDES.map((slide) => slide.seconds);
const SECOND = 1000;
const { TIMER } = GUIDE_NOTES_TEXTS;
const clock = (seconds: number): string => formatClock(seconds * SECOND);

afterEach(() => {
  vi.useRealTimers();
});

describe('useGuideTimer', () => {
  // Red when the time is counted in ticks instead of read from `Date.now()` (the jump of 10 s adds 1 s), when the interval stays after a pause (a timer is pending),
  // when the slide time keeps its start after a new index or grows while paused, or when reset keeps the time.
  it('L06 starts stopped at 0:00 and 15:00; start, pause, continue, new slide, reset, clock jump and unmount', () => {
    vi.useFakeTimers();
    const { result, rerender, unmount } = renderHook(({ index }) => useGuideTimer(BUDGETS, index), { initialProps: { index: 0 } });

    expect(result.current).toMatchObject({ running: false, elapsed: clock(0), planned: clock(LESSON_GUIDE_SECONDS), slideElapsed: clock(0), state: 'idle', stateText: TIMER.IDLE, toggleLabel: TIMER.START });
    expect(result.current.slideBudget).toBe(clock(BUDGETS[0] ?? 0));
    act(() => { vi.advanceTimersByTime(5 * SECOND); });
    expect(result.current.elapsed, 'a stopped timer does not move').toBe(clock(0));

    act(() => { result.current.onToggle(); });
    act(() => { vi.advanceTimersByTime(61 * SECOND); });
    expect(result.current).toMatchObject({ running: true, elapsed: clock(61), toggleLabel: TIMER.PAUSE, state: 'behind', stateText: TIMER.BEHIND });

    act(() => { result.current.onToggle(); });
    expect(vi.getTimerCount(), 'no interval is pending after a pause').toBe(0);
    act(() => { vi.advanceTimersByTime(30 * SECOND); });
    expect(result.current).toMatchObject({ running: false, elapsed: clock(61), toggleLabel: TIMER.START, state: 'behind' });

    act(() => { result.current.onToggle(); });
    act(() => { vi.advanceTimersByTime(4 * SECOND); });
    expect(result.current.elapsed, 'continues from where it paused').toBe(clock(65));

    rerender({ index: 1 });
    expect(result.current.elapsed).toBe(clock(65));
    expect(result.current.slideElapsed, 'a new slide restarts the slide time').toBe(clock(0));
    expect(result.current.slideBudget).toBe(clock(BUDGETS[1] ?? 0));
    act(() => { vi.advanceTimersByTime(3 * SECOND); });
    expect(result.current).toMatchObject({ elapsed: clock(68), slideElapsed: clock(3) });
    act(() => { result.current.onToggle(); });
    act(() => { vi.advanceTimersByTime(5 * SECOND); });
    expect(result.current, 'the slide time does not grow while paused').toMatchObject({ elapsed: clock(68), slideElapsed: clock(3) });

    act(() => { result.current.onReset(); });
    expect(result.current).toMatchObject({ running: false, elapsed: clock(0), slideElapsed: clock(0), state: 'idle', stateText: TIMER.IDLE });
    expect(vi.getTimerCount()).toBe(0);

    act(() => { result.current.onToggle(); });
    vi.setSystemTime(Date.now() + 10 * SECOND);
    act(() => { vi.advanceTimersByTime(TIMER_TICK_MS); });
    expect(result.current.elapsed, 'one tick after the clock jumps adds the jump').toBe(formatClock(10 * SECOND + TIMER_TICK_MS));

    unmount();
    expect(vi.getTimerCount(), 'the interval is cleared on unmount').toBe(0);
  });

  // Red when a new slide is marked at the last tick and not at the moment it is shown (the slide time would read 0:01 after 0.5 s on the slide), or when the slide
  // time of a new index is not 0 before the marking timer has run.
  it('L06 a new slide starts when it is shown, not at the last tick', () => {
    vi.useFakeTimers();
    const { result, rerender } = renderHook(({ index }) => useGuideTimer(BUDGETS, index), { initialProps: { index: 0 } });
    act(() => { result.current.onToggle(); });
    act(() => { vi.advanceTimersByTime(TIMER_TICK_MS); });
    act(() => { vi.advanceTimersByTime(TIMER_TICK_MS / 2); });
    expect(result.current.elapsed, 'the last tick is half a tick old').toBe(clock(1));

    rerender({ index: 1 });
    expect(result.current.slideElapsed, 'before the mark the slide time of a new slide is zero').toBe(clock(0));
    act(() => { vi.advanceTimersByTime(0); });
    act(() => { vi.advanceTimersByTime(TIMER_TICK_MS / 2); });

    expect(result.current.elapsed).toBe(clock(2));
    expect(result.current.slideElapsed, 'half a second on the slide is not a second').toBe(clock(0));
    act(() => { vi.advanceTimersByTime(TIMER_TICK_MS); });
    expect(result.current.slideElapsed).toBe(clock(1));
  });
});
