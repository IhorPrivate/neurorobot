import { describe, expect, it } from 'vitest';

import { formatClock, lessonClock, lessonPhase } from './lessonClock';

const MIN = 60_000;
const BUDGET = 30 * MIN;

describe('lessonClock', () => {
  // Red when remaining is computed from elapsed with the wrong sign, or the warning bound is moved.
  it('T12 remaining is budget minus elapsed; warning under 3 minutes; negative over budget; formatClock floors and clamps', () => {
    expect(lessonClock({ elapsedMs: 10 * MIN, plannedMs: BUDGET })).toMatchObject({ remainingMs: 20 * MIN, warning: false, overtime: false });
    expect(lessonClock({ elapsedMs: 28 * MIN, plannedMs: BUDGET })).toMatchObject({ warning: true, overtime: false });
    const over = lessonClock({ elapsedMs: 31 * MIN, plannedMs: BUDGET });
    expect(over).toMatchObject({ remainingMs: -MIN, warning: false, overtime: true });

    expect(formatClock(65_999)).toBe('1:05');
    expect(formatClock(0)).toBe('0:00');
    expect(formatClock(-5000)).toBe('0:00');
  });

  // Red when the minute starts are compared unscaled.
  it('T13 lessonPhase returns the six phases scaled to the planned duration; none before the start', () => {
    const at = (min: number, planned = BUDGET) => lessonPhase(min * MIN, planned)?.title;
    expect(at(0)).toBe('Подключение');
    expect(at(3)).toBe('Введение');
    expect(at(8)).toBe('Уровень 1: Архитектор');
    expect(at(15)).toBe('Разбор');
    expect(at(19)).toBe('Уровень 2: Тренер');
    expect(at(29)).toBe('Финал');
    expect(at(1.4, 15 * MIN)).toBe('Подключение');
    expect(at(1.6, 15 * MIN)).toBe('Введение');
    expect(lessonPhase(-1, BUDGET)).toBeNull();
    expect(lessonPhase(1000, 0)).toBeNull();
  });
});
