import { LESSON_BASE_MS, LESSON_PHASES, LESSON_WARNING_MS, type LessonPhaseDef } from '@/constants/admin';

const MINUTE_MS = 60_000;
const SECOND_MS = 1000;

/** Input of `lessonClock`. */
export interface LessonClockInput {
  /** Wall-clock time since the start of the lesson, pauses included. */
  elapsedMs: number;
  /** Lesson budget (`SessionTimerDto.plannedDurationMs`). */
  plannedMs: number;
}

/** What the timer shows. */
export interface LessonClock {
  elapsedMs: number;
  /** Budget minus elapsed; negative when over time. */
  remainingMs: number;
  /** Less than three minutes left, and not over time. */
  warning: boolean;
  overtime: boolean;
  phase: LessonPhaseDef | null;
}

/**
 * Phase of the lesson at a time; the minute starts of spec 4 are scaled to the planned duration.
 *
 * @param elapsedMs - time since the start
 * @param plannedMs - lesson budget
 * @returns the last phase that has started, or null before the start
 */
export function lessonPhase(elapsedMs: number, plannedMs: number): LessonPhaseDef | null {
  if (elapsedMs < 0 || plannedMs <= 0) return null;
  const scale = plannedMs / LESSON_BASE_MS;
  let current: LessonPhaseDef | null = null;
  for (const phase of LESSON_PHASES) {
    if (phase.startMinute * MINUTE_MS * scale <= elapsedMs) current = phase;
  }
  return current;
}

/**
 * Remaining time, warning and phase of the lesson.
 *
 * @param input - elapsed time and budget
 */
export function lessonClock({ elapsedMs, plannedMs }: LessonClockInput): LessonClock {
  const remainingMs = plannedMs - elapsedMs;
  return {
    elapsedMs,
    remainingMs,
    warning: remainingMs > 0 && remainingMs < LESSON_WARNING_MS,
    overtime: remainingMs <= 0,
    phase: lessonPhase(elapsedMs, plannedMs),
  };
}

/**
 * `m:ss` of a duration (whole seconds, never negative).
 *
 * @param ms - duration in milliseconds
 */
export function formatClock(ms: number): string {
  const totalSeconds = Math.floor(Math.max(0, ms) / SECOND_MS);
  const minutes = Math.floor(totalSeconds / 60);
  const seconds = totalSeconds % 60;
  return `${String(minutes)}:${String(seconds).padStart(2, '0')}`;
}
